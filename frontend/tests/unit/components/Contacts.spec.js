import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import ElementPlus, { ElMessage, ElMessageBox } from 'element-plus'
import Contacts from '../../../src/views/Contacts.vue'

/*
 * 对象页：对象不删除只停用；停用后记账选不到、历史记录照常显示。
 * 这页要盯住：只读账号没有写入口、停用/恢复先确认（取消不落库）、编辑没改动保存置灰、
 * 卡片上带往来笔数与收发合计、同名同地址的地址要露出来。
 */

vi.mock('vue-router', () => ({
  useRouter: () => ({ replace: vi.fn(), push: vi.fn() })
}))
vi.mock('../../../src/api/contact', () => ({
  pageContacts: vi.fn(),
  createContact: vi.fn(),
  updateContact: vi.fn(),
  changeContactStatus: vi.fn()
}))
vi.mock('../../../src/api/stats', () => ({
  byContact: vi.fn()
}))

import { pageContacts, updateContact, changeContactStatus } from '../../../src/api/contact'
import { byContact } from '../../../src/api/stats'

const rows = [
  { id: 1, name: '王五', address: '幸福小区 3-2-501', remark: '大舅', status: 1 },
  { id: 2, name: '王五', address: '', remark: '', status: 0 }
]

let wrapper = null
let msgOk = null
let msgInfo = null
let confirmBox = null

async function open(role = 'admin') {
  localStorage.setItem('user', JSON.stringify({ userId: 2, role }))
  wrapper = mount(Contacts, { attachTo: document.body, global: { plugins: [ElementPlus] } })
  await flushPromises()
  return wrapper
}

const cardOf = (index) => wrapper.findAll('.person-card')[index]
/* 行内按钮的文字里可能带箭头（往来记录 ›），按包含匹配 */
const btnIn = (index, text) =>
  cardOf(index).findAll('.actions button').find((b) => b.text().includes(text))


beforeEach(async () => {
  vi.clearAllMocks()
  localStorage.clear()
  pageContacts.mockResolvedValue({ records: rows, total: 2 })
  byContact.mockResolvedValue([
    { contactId: 1, count: 3, totalIn: 500, totalOut: 200 }
  ])
  updateContact.mockResolvedValue(null)
  changeContactStatus.mockResolvedValue(null)
  msgOk = vi.spyOn(ElMessage, 'success').mockImplementation(() => {})
  msgInfo = vi.spyOn(ElMessage, 'info').mockImplementation(() => {})
  confirmBox = vi.spyOn(ElMessageBox, 'confirm').mockResolvedValue('confirm')
})

afterEach(() => {
  vi.restoreAllMocks()
  if (wrapper) wrapper.unmount()
  wrapper = null
  document.body.innerHTML = ''
  localStorage.clear()
})

describe('Contacts 列表', () => {
  it('每张卡写姓名与地址，没填地址的明说「未填地址」并标已停用', async () => {
    await open()
    expect(wrapper.findAll('.person-card')).toHaveLength(2)
    expect(cardOf(0).find('.ident h3').text()).toContain('王五')
    expect(cardOf(0).find('.addr').text()).toBe('幸福小区 3-2-501')
    expect(cardOf(0).find('.remark').text()).toBe('大舅')
    expect(cardOf(1).find('.addr').text()).toBe('未填地址')
    expect(cardOf(1).find('.addr').classes()).toContain('none')
    expect(cardOf(1).find('.off-tag').text()).toBe('已停用')
  })

  it('卡片上带这位对象的往来笔数与收发合计，没有统计就整行不出现', async () => {
    await open()
    const stat = cardOf(0).find('.stat-row')
    expect(stat.text()).toContain('3')
    expect(stat.find('.stat.in').text()).toContain('500.00')
    expect(stat.find('.stat.out').text()).toContain('200.00')
    expect(cardOf(1).find('.stat-row').exists()).toBe(false)
  })

  it('只读账号：没有新增、编辑、停用入口，只留「往来记录」', async () => {
    await open('viewer')
    expect(wrapper.find('.page-head button').exists()).toBe(false)
    expect(btnIn(0, '编辑')).toBeUndefined()
    expect(btnIn(0, '停用')).toBeUndefined()
    expect(btnIn(0, '往来记录')).toBeDefined()
  })

  it('已停用的那条给的是「恢复启用」而不是「停用」', async () => {
    await open()
    expect(btnIn(1, '恢复启用')).toBeDefined()
    expect(btnIn(1, '停用')).toBeUndefined()
  })

  it('按关键字搜完没结果：空态换成「换个关键字」并给清空按钮', async () => {
    pageContacts.mockResolvedValue({ records: [], total: 0 })
    await open()
    await wrapper.find('.kw input').setValue('王')
    await new Promise((r) => setTimeout(r, 320))
    await flushPromises()
    expect(wrapper.find('.empty-wrap').text()).toContain('没有匹配的对象')
    expect(wrapper.findAll('.empty-wrap button').map((b) => b.text())).toContain('新增对象')
  })
})

describe('Contacts 编辑', () => {
  it('一模一样地打开再保存：按钮置灰，点了也不发请求', async () => {
    await open()
    await btnIn(0, '编辑').trigger('click')
    await flushPromises()
    const save = wrapper.findAll('.el-dialog button').find((b) => b.text().trim() === '保存')
    expect(save.attributes('disabled')).toBeDefined()
    await save.trigger('click')
    await flushPromises()
    expect(updateContact).not.toHaveBeenCalled()
  })

  it('只多打了两个空格：仍算没改，照样置灰', async () => {
    await open()
    await btnIn(0, '编辑').trigger('click')
    await flushPromises()
    const inputs = wrapper.findAll('.el-dialog input')
    await inputs[0].setValue(' 王五 ')
    await flushPromises()
    const save = wrapper.findAll('.el-dialog button').find((b) => b.text().trim() === '保存')
    expect(save.attributes('disabled')).toBeDefined()
  })

  it('改了地址：保存可用，提交带上 id 与原字段', async () => {
    await open()
    await btnIn(0, '编辑').trigger('click')
    await flushPromises()
    await wrapper.findAll('.el-dialog input')[1].setValue('幸福小区 4-1-101')
    await flushPromises()
    const save = wrapper.findAll('.el-dialog button').find((b) => b.text().trim() === '保存')
    expect(save.attributes('disabled')).toBeUndefined()
    await save.trigger('click')
    await flushPromises()
    expect(updateContact).toHaveBeenCalledTimes(1)
    expect(updateContact.mock.calls[0][0]).toMatchObject({ id: 1, address: '幸福小区 4-1-101' })
    expect(msgOk).toHaveBeenCalledWith('保存成功')
  })

  it('新增对象姓名空着：提示必填，不建', async () => {
    await open()
    await wrapper.findAll('.page-head button')[0].trigger('click')
    await flushPromises()
    await wrapper.findAll('.el-dialog button').find((b) => b.text().trim() === '保存').trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('姓名')
    expect(updateContact).not.toHaveBeenCalled()
  })
})

describe('Contacts 停用与恢复', () => {
  it('停用先确认：文案点明对象、说明历史记录还在，确认键给危险色', async () => {
    await open()
    await btnIn(0, '停用').trigger('click')
    await flushPromises()
    expect(confirmBox).toHaveBeenCalledTimes(1)
    const [message, title, options] = confirmBox.mock.calls[0]
    expect(message).toContain('确定停用「王五」')
    expect(message).toContain('已有的往来记录仍会正常显示')
    expect(title).toBe('停用对象')
    expect(options.confirmButtonClass).toBe('el-button--danger')
    expect(changeContactStatus).toHaveBeenCalledWith(1, 0)
  })

  it('确认框里点取消：不发请求，也不重新拉列表', async () => {
    confirmBox.mockRejectedValueOnce('cancel')
    await open()
    const before = pageContacts.mock.calls.length
    await btnIn(0, '停用').trigger('click')
    await flushPromises()
    expect(changeContactStatus).not.toHaveBeenCalled()
    expect(pageContacts.mock.calls.length).toBe(before)
  })

  it('恢复启用：标题与文案换成恢复那条，确认键不是危险色', async () => {
    await open()
    await btnIn(1, '恢复启用').trigger('click')
    await flushPromises()
    const [message, title, options] = confirmBox.mock.calls[0]
    expect(title).toBe('恢复启用')
    expect(message).toContain('确定恢复启用「王五」')
    expect(options.confirmButtonClass).toBe('')
    expect(changeContactStatus).toHaveBeenCalledWith(2, 1)
  })
})
