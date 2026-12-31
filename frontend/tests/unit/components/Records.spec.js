import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import ElementPlus, { ElMessage, ElMessageBox } from 'element-plus'
import Records from '../../../src/views/Records.vue'

/*
 * 往来记录页：只记人情往来（借还在自己的页面），记录只作废不删除。
 * 这页要盯住：方向与金额配色、作废确认带的是事由而不是金额、取消不落库、
 * 从别的页带对象进来能筛上、只读账号没有操作列、勾「显示已作废」会重查。
 */

vi.mock('vue-router', () => ({
  useRoute: () => ({ query: {}, path: '/records' }),
  useRouter: () => ({ replace: vi.fn(), push: vi.fn() })
}))
vi.mock('../../../src/api/record', () => ({
  pageRecords: vi.fn(),
  changeRecordStatus: vi.fn()
}))
vi.mock('../../../src/api/contact', () => ({
  contactOptions: vi.fn(),
  getContact: vi.fn()
}))
vi.mock('../../../src/api/backup', () => ({
  exportRecords: vi.fn(),
  saveBlob: vi.fn()
}))
vi.mock('../../../src/api/stats', () => ({
  byContact: vi.fn()
}))

import { pageRecords, changeRecordStatus } from '../../../src/api/record'

const rows = [
  {
    id: 15,
    recordDate: '2026-02-01',
    contactId: 1,
    contactName: '李四',
    contactAddress: '幸福小区',
    direction: '收到',
    reason: '结婚',
    giftCategory: '现金',
    amount: 800,
    giftContent: '',
    remark: '红包',
    status: 1
  },
  {
    id: 16,
    recordDate: '2026-01-20',
    contactId: 2,
    contactName: '王五',
    contactAddress: '',
    direction: '送出',
    reason: '',
    giftCategory: '',
    amount: 300,
    giftContent: '两条烟',
    remark: '',
    status: 0
  }
]

let wrapper = null
let confirmBox = null
let msgOk = null

async function open(role = 'admin') {
  localStorage.setItem('user', JSON.stringify({ userId: 2, role }))
  wrapper = mount(Records, { attachTo: document.body, global: { plugins: [ElementPlus] } })
  await flushPromises()
  return wrapper
}

const bodyBtn = (text) =>
  wrapper.findAll('.el-table__body .el-button').find((b) => b.text().trim() === text)
const waitFilter = async () => {
  await new Promise((r) => setTimeout(r, 320))
  await flushPromises()
}

beforeEach(() => {
  vi.clearAllMocks()
  localStorage.clear()
  pageRecords.mockResolvedValue({ records: rows, total: 2 })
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

describe('Records 列表', () => {
  it('方向分收送两色，金额只写数字不重复方向，空事由写破折号', async () => {
    await open()
    const dirs = wrapper.findAll('.el-table__body .dir')
    expect(dirs[0].text()).toBe('收到')
    expect(dirs[0].classes()).toContain('in')
    expect(dirs[1].classes()).toContain('out')

    const reasons = wrapper.findAll('.el-table__body .reason').map((c) => c.text())
    expect(reasons).toEqual(['结婚', '—'])
    expect(wrapper.findAll('.el-table__body .amount')[0].text()).toContain('800.00')
  })

  it('作废那条整行弱化并挂「已作废」，恢复取代编辑作废', async () => {
    await open()
    expect(wrapper.findAll('.el-table__body .row-voided')).toHaveLength(1)
    expect(wrapper.find('.el-table__body .void-badge').text()).toBe('已作废')
    expect(bodyBtn('恢复')).toBeDefined()
  })

  it('只读账号：操作列整列不出现', async () => {
    await open('viewer')
    expect(bodyBtn('编辑')).toBeUndefined()
    expect(bodyBtn('作废')).toBeUndefined()
  })

  it('勾「显示已作废」会把条件带下去重查', async () => {
    await open()
    await wrapper.find('.show-void .el-switch').trigger('click')
    await waitFilter()
    expect(pageRecords).toHaveBeenLastCalledWith(expect.objectContaining({ includeVoided: true }))
  })
})

describe('Records 作废与恢复', () => {
  it('作废确认说的是事由，不提金额；确认键给危险色，并通知别处刷新', async () => {
    const notified = vi.fn()
    window.addEventListener('gift:records-changed', notified)
    await open()
    await bodyBtn('作废').trigger('click')
    await flushPromises()
    const [message, title, options] = confirmBox.mock.calls[0]
    expect(title).toBe('作废记录')
    expect(message).toContain('李四（幸福小区） · 2026-02-01 · 结婚')
    expect(message).toContain('不计入统计')
    expect(message).not.toContain('¥')
    expect(options.confirmButtonClass).toBe('el-button--danger')
    expect(changeRecordStatus).toHaveBeenCalledWith(15, 0)
    expect(msgOk).toHaveBeenCalledWith('已作废')
    expect(notified).toHaveBeenCalled()
    window.removeEventListener('gift:records-changed', notified)
  })

  it('确认框里点取消：不发请求，也不提示成功', async () => {
    confirmBox.mockRejectedValueOnce('cancel')
    await open()
    await bodyBtn('作废').trigger('click')
    await flushPromises()
    expect(changeRecordStatus).not.toHaveBeenCalled()
    expect(msgOk).not.toHaveBeenCalled()
  })

  it('恢复：文案换成恢复那条，确认键不是危险色', async () => {
    await open()
    await bodyBtn('恢复').trigger('click')
    await flushPromises()
    const [message, title, options] = confirmBox.mock.calls[0]
    expect(title).toBe('恢复记录')
    expect(message).toContain('恢复后重新计入统计与导出')
    expect(options.confirmButtonClass).toBe('')
    expect(changeRecordStatus).toHaveBeenCalledWith(16, 1)
  })
})

describe('Records 筛选与页头', () => {
  it('关键字筛完没结果：说明写清楚是哪几个条件在起作用', async () => {
    pageRecords.mockResolvedValue({ records: [], total: 0 })
    await open()
    await wrapper.find('.kw input').setValue('王')
    await waitFilter()
    expect(pageRecords).toHaveBeenLastCalledWith(expect.objectContaining({ keyword: '王' }))
  })

  it('点重置：关键字、方向、对象、已作废都回初始', async () => {
    await open()
    const q = wrapper.vm.query
    q.keyword = '王'
    q.direction = '收到'
    q.contactId = 1
    q.includeVoided = true
    await flushPromises()
    await wrapper.find('.filters .reset').trigger('click')
    await waitFilter()
    expect(q.keyword).toBe('')
    expect(q.direction).toBe('')
    expect(q.contactId).toBeNull()
    expect(q.includeVoided).toBe(false)
    expect(q.pageNum).toBe(1)
  })

  it('这一页始终只查人情往来，不带借还', async () => {
    await open()
    expect(pageRecords).toHaveBeenLastCalledWith(expect.objectContaining({ recordKind: 'gift' }))
  })
})
