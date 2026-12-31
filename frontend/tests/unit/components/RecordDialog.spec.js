import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import ElementPlus, { ElMessage } from 'element-plus'
import RecordDialog from '../../../src/components/RecordDialog.vue'

/*
 * RecordDialog 是「改了才留痕」这条规矩的前端关口：
 * 编辑态一个字没改就置灰保存，点了也不发请求；新记一笔则必须走完整校验。
 * 这些接线靠纯函数单测覆盖不到（那里只验 isRecordDirty 的规则），所以挂起来测。
 */

vi.mock('../../../src/api/record', () => ({
  createRecord: vi.fn(() => Promise.resolve({ id: 9 })),
  updateRecord: vi.fn(() => Promise.resolve({}))
}))

vi.mock('../../../src/api/contact', () => ({
  contactOptions: vi.fn(() => Promise.resolve([])),
  createContact: vi.fn(() => Promise.resolve({ id: 7, name: '张三' })),
  getContact: vi.fn(() => Promise.resolve(null))
}))

import { createRecord, updateRecord } from '../../../src/api/record'

const giftRecord = {
  id: 12,
  recordKind: 'gift',
  contactId: 3,
  contactName: '王五',
  contactAddress: '幸福小区 3-2-501',
  recordDate: '2026-01-05',
  reason: '结婚',
  giftCategory: '现金',
  amount: 500,
  giftContent: '',
  direction: '收到',
  remark: '老同学',
  version: 3
}

let wrapper = null

/* 按按钮上的文字找按钮：Element 会吐一堆空按钮，按 class 找不牢 */
function btn(w, text) {
  return w.findAll('button').find((b) => b.text().replace(/\s+/g, '') === text)
}

async function open(props = {}) {
  wrapper = mount(RecordDialog, {
    props: { modelValue: true, ...props },
    global: { plugins: [ElementPlus] }
  })
  await flushPromises()
  return wrapper
}

let msgInfo = null
let msgWarn = null
let msgOk = null

beforeEach(() => {
  vi.clearAllMocks()
  msgInfo = vi.spyOn(ElMessage, 'info').mockImplementation(() => {})
  msgWarn = vi.spyOn(ElMessage, 'warning').mockImplementation(() => {})
  msgOk = vi.spyOn(ElMessage, 'success').mockImplementation(() => {})
})

afterEach(() => {
  vi.restoreAllMocks()
  if (wrapper) wrapper.unmount()
  wrapper = null
  document.body.innerHTML = ''
})

describe('RecordDialog 编辑态：没改动不许留痕', () => {
  it('打开编辑：标题写「编辑往来」，类型锁定不给切换，保存按钮置灰', async () => {
    const w = await open({ record: giftRecord })
    expect(w.find('.dlg-head-t').text()).toBe('编辑往来')
    expect(w.find('.kind-switch').exists()).toBe(false)
    expect(w.find('.kind-lock').text()).toContain('人情往来')
    expect(btn(w, '保存').attributes('disabled')).toBeDefined()
  })

  it('点置灰的保存：什么都不发生，不发请求也不关窗', async () => {
    const w = await open({ record: giftRecord })
    await btn(w, '保存').trigger('click')
    await flushPromises()
    expect(msgInfo).not.toHaveBeenCalled()
    expect(updateRecord).not.toHaveBeenCalled()
    expect(w.emitted('update:modelValue')).toBeUndefined()
  })

  it('改了又改回去：按钮重新置灰，回到「点了也没反应」的状态', async () => {
    const w = await open({ record: giftRecord })
    await w.find('textarea').setValue('老同学，已回礼')
    await flushPromises()
    expect(btn(w, '保存').attributes('disabled')).toBeUndefined()
    await w.find('textarea').setValue('老同学')
    await flushPromises()
    expect(btn(w, '保存').attributes('disabled')).toBeDefined()
  })

  it('备注只多加首尾空格：仍算没改动，保存按钮保持置灰', async () => {
    const w = await open({ record: giftRecord })
    await w.find('textarea').setValue('  老同学  ')
    await flushPromises()
    expect(btn(w, '保存').attributes('disabled')).toBeDefined()
  })

  it('备注真改了：保存按钮变可用，点下去走更新并通知父级刷新', async () => {
    const w = await open({ record: giftRecord })
    await w.find('textarea').setValue('老同学，已回礼')
    await flushPromises()
    expect(btn(w, '保存').attributes('disabled')).toBeUndefined()
    await btn(w, '保存').trigger('click')
    await flushPromises()
    expect(updateRecord).toHaveBeenCalledTimes(1)
    expect(msgOk).toHaveBeenCalledWith('保存成功')
    expect(w.emitted('saved')).toBeTruthy()
    expect(w.emitted('update:modelValue').at(-1)).toEqual([false])
  })
})

describe('RecordDialog 新记一笔：校验与连续录入', () => {
  it('新记一笔不置灰，没选对象就点保存：提示选对象且不发请求', async () => {
    const w = await open()
    expect(w.find('.dlg-head-t').text()).toBe('记一笔')
    const save = btn(w, '保存并下一条')
    expect(save.attributes('disabled')).toBeUndefined()
    await save.trigger('click')
    await flushPromises()
    expect(msgWarn).toHaveBeenCalledWith('请选择往来对象')
    expect(createRecord).not.toHaveBeenCalled()
  })

  it('人情往来金额留空可以存：按金额不详记，不拦成 0 元', async () => {
    const w = await open({ defaultContactId: 3 })
    expect(w.text()).toContain('金额不详')
    await btn(w, '保存并下一条').trigger('click')
    await flushPromises()
    expect(createRecord).toHaveBeenCalledTimes(1)
    expect(createRecord.mock.calls[0][0].amount).toBe(null)
    expect(msgOk).toHaveBeenCalledWith('已记下第 1 条')
  })

  it('借还模式：四类卡替掉方向单选，缺金额直接拦下', async () => {
    const w = await open({ defaultKind: 'debt', defaultContactId: 3 })
    expect(w.find('.dlg-head-t').text()).toBe('记一笔借还')
    expect(w.findAll('.debt-type')).toHaveLength(4)
    expect(w.findAll('.debt-type').map((b) => b.text().replace(/\s+/g, ''))).toEqual([
      '借出我借给他',
      '收回他还给我',
      '借入他借给我',
      '偿还我还给他'
    ])
    expect(w.text()).not.toContain('方向')
    await btn(w, '保存并下一条').trigger('click')
    await flushPromises()
    expect(msgWarn).toHaveBeenCalledWith('借还的金额要填')
    expect(createRecord).not.toHaveBeenCalled()
  })

  it('顶部切类型：切到借还出四类卡，切回人情往来收回四类卡', async () => {
    const w = await open({ defaultContactId: 3 })
    const [giftTab, debtTab] = w.findAll('.kind-switch button')
    expect(giftTab.classes()).toContain('on')
    await debtTab.trigger('click')
    expect(w.findAll('.debt-type')).toHaveLength(4)
    expect(w.find('.debt-type.on').exists()).toBe(true)
    await giftTab.trigger('click')
    expect(w.findAll('.debt-type')).toHaveLength(0)
    expect(w.text()).toContain('方向')
  })

  it('存下一条后：计数写在底部，表单清空等下一条', async () => {
    const w = await open({ defaultContactId: 3 })
    await w.find('textarea').setValue('第一条的备注')
    await btn(w, '保存并下一条').trigger('click')
    await flushPromises()
    const cnt = w.find('.dlg-foot .cnt')
    expect(cnt.exists()).toBe(true)
    expect(cnt.text().replace(/\s+/g, '')).toContain('本次已录1条')
    expect(w.find('textarea').element.value).toBe('')
  })
})

describe('RecordDialog 关窗与就地建档', () => {
  it('右上角 ✕ 关窗：只发 update:modelValue=false，不碰接口', async () => {
    const w = await open({ record: giftRecord })
    await w.find('.dlg-x').trigger('click')
    expect(w.emitted('update:modelValue')).toEqual([[false]])
    expect(updateRecord).not.toHaveBeenCalled()
  })

  it('记账当口能补建档：点「＋ 新建」弹出新建对象抽屉', async () => {
    const w = await open({ defaultContactId: 3 })
    await w.find('.pick-new').trigger('click')
    await flushPromises()
    const dlg = document.body.querySelector('.quick-contact')
    expect(dlg).not.toBeNull()
    expect(dlg.textContent).toContain('新建往来对象')
  })
})
