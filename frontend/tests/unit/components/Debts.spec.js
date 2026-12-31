import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import ElementPlus, { ElMessage, ElMessageBox } from 'element-plus'
import Debts from '../../../src/views/Debts.vue'

/*
 * 借还页：亲友之间只记流水，余额自己轧。
 * 这页要盯住：三个汇总数（应收/应付/净债权）怎么读、按对象点一行能筛出他的流水、
 * 四类各带什么方向符号、作废要确认且取消不落库、只读账号没有操作列。
 */

vi.mock('vue-router', () => ({
  useRouter: () => ({ replace: vi.fn(), push: vi.fn() })
}))
vi.mock('../../../src/api/record', () => ({
  pageDebts: vi.fn(),
  debtSummary: vi.fn(),
  changeRecordStatus: vi.fn()
}))
vi.mock('../../../src/api/contact', () => ({
  contactOptions: vi.fn()
}))
vi.mock('../../../src/api/backup', () => ({
  exportRecords: vi.fn(),
  saveBlob: vi.fn()
}))

import { pageDebts, debtSummary, changeRecordStatus } from '../../../src/api/record'

const rows = [
  {
    id: 11,
    recordDate: '2026-01-05',
    contactId: 1,
    contactName: '王五',
    contactAddress: '幸福小区',
    debtSubType: 'lend',
    amount: 500,
    remark: '周转',
    status: 1
  },
  {
    id: 12,
    recordDate: '2026-02-01',
    contactId: 2,
    contactName: '李四',
    contactAddress: '',
    debtSubType: 'repay',
    amount: 200,
    remark: '',
    status: 0
  }
]

const summary = {
  receivable: 500,
  payable: 700,
  net: -200,
  debtorCount: 1,
  creditorCount: 1,
  contacts: [
    { contactId: 1, contactName: '王五', contactAddress: '幸福小区', net: 500 },
    { contactId: 2, contactName: '李四', contactAddress: '', net: -700 },
    { contactId: 3, contactName: '小姨', contactAddress: '', net: 0 }
  ]
}

let wrapper = null
let confirmBox = null
let msgOk = null

async function open(role = 'admin') {
  localStorage.setItem('user', JSON.stringify({ userId: 2, role }))
  wrapper = mount(Debts, { attachTo: document.body, global: { plugins: [ElementPlus] } })
  await flushPromises()
  return wrapper
}

/* Element 的表格还有一份量宽用的隐藏副本，行内按钮要落在 .el-table__body 里 */
const bodyBtn = (text) =>
  wrapper
    .findAll('.el-table__body .el-button')
    .find((b) => b.text().trim() === text)
const sumOf = (cls) => wrapper.find(`.sum.${cls}`)
const queryOf = () => wrapper.vm.query

/* 筛选变化后列表是延时重查的（怕连点一串条件各查一次），用例里等过这段 */
const waitFilter = async () => {
  await new Promise((r) => setTimeout(r, 320))
  await flushPromises()
}

beforeEach(() => {
  vi.clearAllMocks()
  localStorage.clear()
  pageDebts.mockResolvedValue({ records: rows, total: 2 })
  debtSummary.mockResolvedValue(summary)
  changeRecordStatus.mockResolvedValue(null)
  confirmBox = vi.spyOn(ElMessageBox, 'confirm').mockResolvedValue('confirm')
  msgOk = vi.spyOn(ElMessage, 'success').mockImplementation(() => {})
})

afterEach(() => {
  vi.restoreAllMocks()
  if (wrapper) wrapper.unmount()
  wrapper = null
  document.body.innerHTML = ''
  localStorage.clear()
})

describe('Debts 三个汇总数', () => {
  it('应收、应付各写金额与人数，净债权为负时走负号并说明「整体是我欠人」', async () => {
    await open()
    expect(sumOf('in').find('.v').text()).toBe('¥500.00')
    expect(sumOf('in').find('em').text()).toBe('1 人')
    expect(sumOf('out').find('.v').text()).toBe('¥700.00')

    const net = sumOf('net')
    expect(net.find('.v').text()).toBe('−¥200.00')
    expect(net.find('.v').classes()).toContain('neg')
    expect(net.find('em').text()).toBe('整体是我欠人')
  })

  it('两清时写「¥0.00／两清」，不写负号也不提示谁欠谁', async () => {
    debtSummary.mockResolvedValue({ ...summary, receivable: 300, payable: 300, net: 0 })
    await open()
    const net = sumOf('net')
    expect(net.find('.v').text()).toBe('¥0.00')
    expect(net.find('.v').classes()).not.toContain('neg')
    expect(net.find('em').text()).toBe('两清')
  })
})

describe('Debts 按对象点一行', () => {
  it('点一张卡就带上这个对象筛流水，净值写清方向，已两清的写「已清」', async () => {
    await open()
    const cards = wrapper.findAll('.who-item')
    expect(cards).toHaveLength(3)
    expect(cards[0].find('.who-net').text()).toBe('¥500.00')
    expect(cards[1].find('.who-net').text()).toBe('−¥700.00')
    expect(cards[2].find('.who-net').text()).toBe('已清')

    await cards[1].trigger('click')
    await waitFilter()
    expect(pageDebts).toHaveBeenLastCalledWith(expect.objectContaining({ contactId: 2 }))
    expect(wrapper.findAll('.who-item')[1].classes()).toContain('on')
  })

  it('再点同一张卡回全部', async () => {
    await open()
    const card = () => wrapper.findAll('.who-item')[0]
    await card().trigger('click')
    await waitFilter()
    expect(pageDebts).toHaveBeenLastCalledWith(expect.objectContaining({ contactId: 1 }))
    await card().trigger('click')
    await waitFilter()
    expect(pageDebts).toHaveBeenLastCalledWith(expect.objectContaining({ contactId: null }))
  })
})

describe('Debts 流水列表', () => {
  it('类型写中文、金额带方向号：借出是 +，偿还是 −', async () => {
    await open()
    const types = wrapper.findAll('.el-table__body .dtype').map((c) => c.text())
    expect(types).toEqual(['借出', '偿还'])
    const amounts = wrapper.findAll('.el-table__body .amount').map((c) => c.text().trim())
    expect(amounts[0]).toBe('+¥500.00')
    expect(amounts[1]).toBe('−¥200.00')
    expect(wrapper.findAll('.el-table__body .amount')[0].classes()).toContain('lend')
  })

  it('作废的那条整行弱化并挂「已作废」，恢复按钮取代编辑作废', async () => {
    await open()
    expect(wrapper.findAll('.el-table__body .row-voided')).toHaveLength(1)
    expect(wrapper.find('.el-table__body .void-badge').text()).toBe('已作废')
    expect(bodyBtn('恢复')).toBeDefined()
    expect(bodyBtn('作废')).toBeDefined() // 第一行的
  })

  it('只读账号：操作列整列不出现', async () => {
    await open('viewer')
    expect(bodyBtn('编辑')).toBeUndefined()
    expect(bodyBtn('作废')).toBeUndefined()
  })

  it('没记过借还与筛到空，两种空态说法不一样', async () => {
    pageDebts.mockResolvedValue({ records: [], total: 0 })
    await open()
    expect(wrapper.find('.el-empty__description').text()).toContain('还没有借还记录')

    queryOf().debtSubType = 'borrow'
    await flushPromises()
    expect(wrapper.find('.el-empty__description').text()).toContain('换个筛选')
  })
})

describe('Debts 作废与恢复', () => {
  it('作废先确认：文案点明对象、日期、类型与金额，确认键给危险色', async () => {
    await open()
    await bodyBtn('作废').trigger('click')
    await flushPromises()
    const [message, title, options] = confirmBox.mock.calls[0]
    expect(title).toBe('作废借还')
    expect(message).toContain('王五（幸福小区） · 2026-01-05 · 借出 ¥500.00')
    expect(message).toContain('不再算进余额')
    expect(options.confirmButtonClass).toBe('el-button--danger')
    expect(changeRecordStatus).toHaveBeenCalledWith(11, 0)
    expect(msgOk).toHaveBeenCalledWith('已作废')
  })

  it('确认框里点取消：不发请求，列表也不重拉', async () => {
    confirmBox.mockRejectedValueOnce('cancel')
    await open()
    const before = pageDebts.mock.calls.length
    await bodyBtn('作废').trigger('click')
    await flushPromises()
    expect(changeRecordStatus).not.toHaveBeenCalled()
    expect(pageDebts.mock.calls.length).toBe(before)
  })

  it('恢复：标题换掉，确认键不是危险色', async () => {
    await open()
    await bodyBtn('恢复').trigger('click')
    await flushPromises()
    const [message, title, options] = confirmBox.mock.calls[0]
    expect(title).toBe('恢复借还')
    expect(message.startsWith('确定恢复')).toBe(true)
    expect(options.confirmButtonClass).toBe('')
    expect(changeRecordStatus).toHaveBeenCalledWith(12, 1)
  })
})

describe('Debts 筛选', () => {
  it('类型下拉点开给的就是借还四类，不多不少', async () => {
    await open()
    await wrapper.findAll('.sel').at(0).trigger('click')
    await flushPromises()
    const labels = Array.from(document.querySelectorAll('.el-select-dropdown__item')).map((e) =>
      e.textContent.trim()
    )
    expect(labels).toEqual(['借出', '收回', '借入', '偿还'])
  })

  it('点重置：关键字与类型都回到初始，页码回第一页', async () => {
    await open()
    const q = queryOf()
    q.keyword = '王'
    q.debtSubType = 'lend'
    q.pageNum = 3
    await flushPromises()
    await wrapper.find('.filters .reset').trigger('click')
    await flushPromises()
    expect(q.keyword).toBe('')
    expect(q.debtSubType).toBe('')
    expect(q.pageNum).toBe(1)
  })
})
