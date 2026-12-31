import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import RecordRangeCheck from '../../../src/components/RecordRangeCheck.vue'

/*
 * 条目区间核对：对着纸本按「第几页第几条」点数，所以这里最容易错的是
 * 净额的正负号、段内小计、金额不详的笔数，以及翻段时请求的区间对不对。
 * 弹窗是 append-to-body 并 Teleport 到 body 的，断言统一查 document。
 */

const rangeResult = {
  totalNo: 48,
  startNo: 1,
  endNo: 20,
  count: 20,
  inCount: 12,
  inSum: 3000,
  outCount: 8,
  outSum: 3310,
  unknownCount: 2,
  records: [
    {
      id: 1,
      recordDate: '2026-01-01',
      contactName: '王五',
      contactAddress: '幸福小区 3-2-501',
      reason: '结婚',
      giftCategory: '现金',
      direction: '收到',
      amount: 500
    },
    {
      id: 2,
      recordDate: '2026-01-02',
      contactName: '李四',
      contactAddress: '',
      reason: '',
      giftCategory: '',
      direction: '送出',
      amount: null
    }
  ]
}

vi.mock('../../../src/api/record', () => ({
  recordRange: vi.fn(() => Promise.resolve(rangeResult))
}))

import { recordRange } from '../../../src/api/record'

let wrapper = null

async function open(filter = {}) {
  // 真界面上弹窗是关着的，点「区间核对」才变成打开；查数据跟在 modelValue 变 true 上，
  // 所以这里也照真实路径走一遍，不直接带着 true 挂载
  wrapper = mount(RecordRangeCheck, {
    props: { modelValue: false, filter },
    attachTo: document.body,
    global: { plugins: [ElementPlus] }
  })
  await wrapper.setProps({ modelValue: true })
  await flushPromises()
  return wrapper
}

const $ = (sel) => document.body.querySelector(sel)
const $$ = (sel) => [...document.body.querySelectorAll(sel)]

beforeEach(() => {
  vi.clearAllMocks()
  document.body.innerHTML = ''
})

afterEach(() => {
  if (wrapper) wrapper.unmount()
  wrapper = null
  document.body.innerHTML = ''
})

describe('RecordRangeCheck 开窗即查', () => {
  it('打开就按当前筛选查第 1–20 条，标题写「条目区间核对」', async () => {
    await open({ keyword: '王', recordKind: 'gift' })
    expect(recordRange).toHaveBeenCalledTimes(1)
    expect(recordRange.mock.calls[0][0]).toMatchObject({
      keyword: '王',
      recordKind: 'gift',
      startNo: 1,
      endNo: 20
    })
    expect($('.range-dialog').textContent).toContain('条目区间核对')
    expect($('.total-hint').textContent).toContain('48')
  })

  it('段内小计与净额：收 3000、送 3310，净额为 −¥310.00 且标成支出色', async () => {
    await open()
    expect($('.sum.in .v').textContent.replace(/\s+/g, '')).toContain('¥3000.00')
    expect($('.sum.in .v').textContent).toContain('12 笔')
    expect($('.sum.out .v').textContent.replace(/\s+/g, '')).toContain('¥3310.00')
    const net = $('.sum.net .v')
    expect(net.textContent.trim()).toBe('−¥310.00')
    expect(net.className).toContain('out')
  })

  it('段里有没写金额的笔：单独提示，不当成 0 元混过去', async () => {
    await open()
    expect($('.unknown').textContent).toContain('没写金额')
    expect($('.unknown').textContent).toContain('2')
  })
})

describe('RecordRangeCheck 明细行', () => {
  it('序号接着段首排、送出标「送」、金额不详照实写', async () => {
    await open()
    const rows = $$('.d-row')
    expect(rows).toHaveLength(2)
    expect(rows[0].querySelector('.idx').textContent.trim()).toBe('1')
    expect(rows[0].textContent).toContain('¥500.00')
    expect(rows[0].querySelector('.right').textContent).toContain('收')
    expect(rows[1].querySelector('.right').textContent).toContain('送')
    expect(rows[1].querySelector('.right').textContent).toContain('金额不详')
  })
})

describe('RecordRangeCheck 翻段', () => {
  it('点「下一页」：区间按段长推进到 21–40，并照新区间再查一次', async () => {
    await open()
    const next = $$('.quick button').find((b) => b.textContent.trim() === '下一页')
    next.click()
    await flushPromises()
    // 改序号后停手 300ms 才发请求，避免按一下刷一次接口
    await new Promise((r) => setTimeout(r, 420))
    await flushPromises()
    expect(recordRange).toHaveBeenCalledTimes(2)
    expect(recordRange.mock.calls[1][0]).toMatchObject({ startNo: 21, endNo: 40 })
  })
})
