import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import Stats from '../../../src/views/Stats.vue'

/*
 * 概览页：净额的正负与配色、两岸占比、条形图上限、金额不详的提示，都由 utils/stats.js 算。
 * 这里盯的是「算出来的东西有没有正确接到界面上」：负净额要写 −¥ 且走支出色，占比要凑满 100%。
 */

vi.mock('vue-router', () => ({
  useRouter: () => ({ replace: vi.fn(), push: vi.fn() })
}))
vi.mock('../../../src/api/stats', () => ({
  overview: vi.fn(),
  byContact: vi.fn(),
  byYear: vi.fn(),
  byReason: vi.fn(),
  byCategory: vi.fn()
}))
vi.mock('../../../src/api/contact', () => ({
  contactOptions: vi.fn()
}))

import { overview, byYear, byReason, byCategory, byContact } from '../../../src/api/stats'

let wrapper = null

const overviewOut = {
  totalCount: 7,
  totalIn: 300,
  totalOut: 900,
  unknownAmountCount: 2
}

async function open() {
  wrapper = mount(Stats, { attachTo: document.body, global: { plugins: [ElementPlus] } })
  await flushPromises()
  return wrapper
}

const kpiByLabel = (label) =>
  wrapper.findAll('.kpi').find((k) => k.find('.label').text() === label)

beforeEach(() => {
  vi.clearAllMocks()
  overview.mockResolvedValue(overviewOut)
  byReason.mockResolvedValue([
    { name: '结婚', count: 3, totalIn: 900, totalOut: 100 },
    { name: '生日', count: 2, totalIn: 0, totalOut: 700 }
  ])
  byCategory.mockResolvedValue([{ name: '现金', count: 5, totalIn: 300, totalOut: 900 }])
  byYear.mockResolvedValue([{ year: 2026, count: 7, totalIn: 300, totalOut: 900 }])
  byContact.mockResolvedValue([])
  vi.spyOn(console, 'warn').mockImplementation(() => {})
})

afterEach(() => {
  vi.restoreAllMocks()
  if (wrapper) wrapper.unmount()
  wrapper = null
  document.body.innerHTML = ''
  vi.useRealTimers()
})

describe('Stats 净额与占比', () => {
  it('送出多于收到：净额写 −¥ 并走支出色，下面一句提醒该回礼了', async () => {
    await open()
    const kpi = kpiByLabel('净额（收到 − 送出）')
    const value = kpi.find('.value')
    expect(value.classes()).toContain('money-out')
    expect(value.text()).toContain('−¥')
    expect(value.text()).toContain('600.00')
    expect(kpi.find('.kpi-note').text()).toBe('人情待还，记得回礼')
  })

  it('收 300 送 900：占比 25% / 75%，两段加起来正好 100', async () => {
    await open()
    const legend = wrapper.findAll('.legend .lg').map((x) => x.text())
    expect(legend[0]).toContain('收到 25%')
    expect(legend[1]).toContain('送出 75%')
  })

  it('环形图两段：前一段从 0 起，后一段接着前一段的位移', async () => {
    await open()
    const rings = wrapper.findAll('circle.ring')
    expect(rings).toHaveLength(2)
    const first = rings[0].attributes('style')
    const second = rings[1].attributes('style')
    expect(first).toContain('stroke-dashoffset: 0')
    // 后一段不从头起，接在前一段之后
    expect(second).toContain('stroke-dashoffset: -')
    expect(second).not.toBe(first)
  })

  it('有实物没填金额：说明金额合计没把它们算成 0 元', async () => {
    await open()
    expect(kpiByLabel('记录总数').find('.kpi-note').text()).toBe('其中 2 笔未填金额（实物）')
  })

  it('一笔都没缺金额时说「全部往来条目」', async () => {
    overview.mockResolvedValue({ ...overviewOut, unknownAmountCount: 0 })
    await open()
    expect(kpiByLabel('记录总数').find('.kpi-note').text()).toBe('全部往来条目')
  })
})

describe('Stats 条形图', () => {
  it('按事由：最大的那条铺满，其余按比例缩，不比它长', async () => {
    await open()
    const rows = wrapper.findAll('.panel .bars .bar-row')
    expect(rows.length).toBeGreaterThanOrEqual(2)
    const widths = rows
      .map((r) => r.findAll('.bar').map((b) => parseFloat(b.attributes('style').match(/width:\s*([\d.]+)%/)?.[1] || '0')))
      .flat()
    const max = Math.max(...widths)
    expect(max).toBeCloseTo(100, 5)
    expect(widths.every((w) => w <= 100)).toBe(true)
  })

  it('空数据时给空态文案，不留一条零宽的横条', async () => {
    byReason.mockResolvedValue([])
    byYear.mockResolvedValue([])
    byCategory.mockResolvedValue([])
    await open()
    expect(wrapper.text()).toContain('还没有跨年的记录')
    expect(wrapper.text()).toContain('还没有可统计的往来记录')
    expect(wrapper.text()).toContain('还没有数据')
  })
})

describe('Stats 按对象查', () => {
  it('没选对象时只有引导语，不出现统计块', async () => {
    await open()
    expect(wrapper.find('.person-sum').exists()).toBe(false)
    expect(wrapper.find('.ps-empty').text()).toContain('选一位对象')
  })

  it('选中后显示这位对象的笔数与收发', async () => {
    byContact.mockResolvedValue([
      { contactId: 5, contactName: '王五', contactAddress: '幸福小区', count: 3, totalIn: 500, totalOut: 200 }
    ])
    await open()
    wrapper.vm.picked = 5
    await wrapper.vm.onPick(5)
    await flushPromises()
    const sum = wrapper.find('.person-sum')
    expect(sum.find('.who').text()).toContain('王五')
    expect(sum.find('.addr').text()).toBe('幸福小区')
    expect(sum.find('.ps-body').text()).toContain('3')
    expect(sum.find('.ps-item.in').text()).toContain('500.00')
  })

  it('把选择清掉：统计块收回去', async () => {
    byContact.mockResolvedValue([
      { contactId: 5, contactName: '王五', count: 1, totalIn: 100, totalOut: 0 }
    ])
    await open()
    await wrapper.vm.onPick(5)
    await flushPromises()
    await wrapper.vm.onPick(null)
    await flushPromises()
    expect(wrapper.find('.person-sum').exists()).toBe(false)
  })
})
