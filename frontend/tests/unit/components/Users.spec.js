import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import ElementPlus, { ElMessage, ElMessageBox } from 'element-plus'
import Users from '../../../src/views/Users.vue'

/*
 * 用户管理页：谁能停用、谁能重置密码、编辑没改能不能保存，全在这一页判。
 * 内置管理员必须改不了角色也停用不掉；本人只能去别处改自己的密码。
 */

vi.mock('../../../src/api/user', () => ({
  listUsers: vi.fn(),
  createUser: vi.fn(),
  updateUser: vi.fn(),
  changeUserStatus: vi.fn(),
  resetUserPassword: vi.fn()
}))

import {
  listUsers,
  createUser,
  updateUser,
  resetUserPassword
} from '../../../src/api/user'

const rows = [
  { id: 1, username: 'admin', realName: '爸爸', role: 'admin', status: 1 },
  { id: 2, username: 'luru', realName: '妈妈', role: 'normal', status: 1 },
  { id: 3, username: 'zhidu', realName: '小姨', role: 'viewer', status: 0 }
]

let wrapper = null
let msgInfo = null
let msgWarn = null
let msgOk = null
let confirmBox = null

async function open(currentUserId = 2) {
  localStorage.setItem('user', JSON.stringify({ userId: currentUserId, username: 'luru' }))
  wrapper = mount(Users, { attachTo: document.body, global: { plugins: [ElementPlus] } })
  await flushPromises()
  return wrapper
}

const rowOf = (username) =>
  wrapper.findAll('.user-row').find((r) => r.find('.account').text() === username)
const opIn = (username, text) =>
  rowOf(username).findAll('.ops button').find((b) => b.text().trim() === text)
const dlgSave = () =>
  wrapper.findAll('.el-dialog button').find((b) => b.text().trim() === '保存')

beforeEach(() => {
  vi.clearAllMocks()
  localStorage.clear()
  listUsers.mockResolvedValue(rows)
  createUser.mockResolvedValue('Ab3#kx9mQv7z')
  resetUserPassword.mockResolvedValue('Zy7$pwKq2nLv')
  msgInfo = vi.spyOn(ElMessage, 'info').mockImplementation(() => {})
  msgWarn = vi.spyOn(ElMessage, 'warning').mockImplementation(() => {})
  msgOk = vi.spyOn(ElMessage, 'success').mockImplementation(() => {})
  confirmBox = vi.spyOn(ElMessageBox, 'confirm').mockResolvedValue('confirm')
})

afterEach(() => {
  vi.restoreAllMocks()
  if (wrapper) wrapper.unmount()
  wrapper = null
  localStorage.clear()
  document.body.innerHTML = ''
})

describe('Users 列表与受保护的账号', () => {
  it('列出账号并标出「本人」与内置管理员，角色照实写', async () => {
    await open(2)
    expect(wrapper.findAll('.user-row')).toHaveLength(3)
    expect(rowOf('luru').find('.me').exists()).toBe(true)
    expect(rowOf('admin').find('.builtin-tag').exists()).toBe(true)
    expect(rowOf('admin').find('.badge').text()).toBe('管理员')
    expect(rowOf('luru').find('.badge').text()).toBe('录入')
    expect(rowOf('zhidu').find('.state').text()).toBe('已停用')
  })

  it('本人那一行：重置密码与停用都点不了', async () => {
    await open(2)
    expect(opIn('luru', '重置密码').attributes('disabled')).toBeDefined()
    expect(opIn('luru', '停用').attributes('disabled')).toBeDefined()
    expect(opIn('luru', '编辑').attributes('disabled')).toBeUndefined()
  })

  it('内置管理员：停用点不了，说明写「内置管理员不能停用」', async () => {
    await open(2)
    const off = opIn('admin', '停用')
    expect(off.attributes('disabled')).toBeDefined()
    expect(off.attributes('title')).toBe('内置管理员不能停用')
  })

  it('已停用的账号给的是「启用」而不是「停用」', async () => {
    await open(2)
    expect(opIn('zhidu', '启用').exists()).toBe(true)
    expect(opIn('zhidu', '停用')).toBeUndefined()
  })
})

describe('Users 编辑账号', () => {
  it('姓名角色都没改：保存置灰，点也不发请求', async () => {
    await open(2)
    await opIn('luru', '编辑').trigger('click')
    await flushPromises()
    const save = dlgSave()
    expect(save.attributes('disabled')).toBeDefined()
    await save.trigger('click')
    await flushPromises()
    expect(updateUser).not.toHaveBeenCalled()
  })

  it('改了姓名：保存变可用，提交时只带资料、不带密码', async () => {
    await open(2)
    await opIn('luru', '编辑').trigger('click')
    await flushPromises()
    const nameInput = wrapper.findAll('.user-form input')[1]
    await nameInput.setValue('妈妈（改）')
    await flushPromises()
    expect(dlgSave().attributes('disabled')).toBeUndefined()
    await dlgSave().trigger('click')
    await flushPromises()
    expect(updateUser).toHaveBeenCalledTimes(1)
    expect(updateUser.mock.calls[0][0]).toEqual({
      id: 2,
      username: 'luru',
      realName: '妈妈（改）',
      role: 'normal'
    })
    expect(msgOk).toHaveBeenCalledWith('保存成功')
  })

  it('编辑内置管理员：角色锁定且写明不能改', async () => {
    await open(2)
    await opIn('admin', '编辑').trigger('click')
    await flushPromises()
    expect(wrapper.find('.dlg-notes').text()).toContain('内置管理员的角色固定为管理员')
    expect(wrapper.find('.user-form .el-select input').attributes('disabled')).toBeDefined()
  })

  it('编辑自己：提示去账号菜单改密码，不在这里重置', async () => {
    await open(2)
    await opIn('luru', '编辑').trigger('click')
    await flushPromises()
    expect(wrapper.find('.dlg-notes').text()).toContain('点右上角账号 →「改密码」')
  })
})

describe('Users 新增账号', () => {
  it('账号空着就保存：提示必填，不建号', async () => {
    await open(2)
    await wrapper.findAll('.page-head button')[0].trigger('click')
    await flushPromises()
    await dlgSave().trigger('click')
    await flushPromises()
    expect(msgWarn).toHaveBeenCalledWith('账号不能为空')
    expect(createUser).not.toHaveBeenCalled()
  })

  it('建号不填密码：系统生成，弹窗只显示这一次并带上账号', async () => {
    await open(2)
    await wrapper.findAll('.page-head button')[0].trigger('click')
    await flushPromises()
    await wrapper.find('.user-form input[maxlength="50"]').setValue('luru2')
    await dlgSave().trigger('click')
    await flushPromises()
    expect(createUser).toHaveBeenCalledWith({ username: 'luru2', realName: '', role: 'normal' })
    expect(wrapper.find('.reset-pwd').text()).toBe('Ab3#kx9mQv7z')
    expect(wrapper.find('.reset-lead').text()).toContain('登录后必须先改掉')
    expect(wrapper.text()).toContain('账号已建好')
  })
})

describe('Users 重置密码', () => {
  it('重置别人的密码：先确认，确认后给出新的随机密码', async () => {
    await open(2)
    await opIn('zhidu', '重置密码').trigger('click')
    await flushPromises()
    expect(confirmBox).toHaveBeenCalledTimes(1)
    expect(resetUserPassword).toHaveBeenCalledWith(3)
    expect(wrapper.find('.reset-pwd').text()).toBe('Zy7$pwKq2nLv')
    expect(wrapper.find('.reset-lead').text()).toContain('旧密码立刻作废')
  })

  it('确认框里点了取消：不重置、不弹新密码', async () => {
    confirmBox.mockRejectedValueOnce('cancel')
    await open(2)
    await opIn('zhidu', '重置密码').trigger('click')
    await flushPromises()
    expect(resetUserPassword).not.toHaveBeenCalled()
    expect(wrapper.find('.reset-pwd').exists()).toBe(false)
  })
})
