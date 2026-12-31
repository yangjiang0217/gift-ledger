import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import ElementPlus, { ElMessage } from 'element-plus'
import MobileMe from '../../../src/views/MobileMe.vue'

/*
 * 手机端「我的」：头像、姓名、登录密码、管理入口都在这一页。
 * 这页要盯住：只读账号看不到备份与用户管理、姓名没改不发请求、
 * 改密码先把不合规挡住（带位置、不回显密码）、改完换 token 并清首登标记。
 */

const replaceSpy = vi.fn()
vi.mock('vue-router', async (importOriginal) => {
  const actual = await importOriginal()
  return { ...actual, useRouter: () => ({ replace: replaceSpy, push: vi.fn() }) }
})
vi.mock('../../../src/composables/useBackup', async () => {
  const { ref } = await import('vue')
  return { useBackup: () => ({ backuping: ref(false), backupNow: vi.fn() }) }
})
vi.mock('../../../src/api/user', () => ({
  updateProfile: vi.fn(),
  changeMyPassword: vi.fn()
}))

import { updateProfile, changeMyPassword } from '../../../src/api/user'

let wrapper = null
let msgOk = null
let msgWarn = null
let msgInfo = null

async function open(user = {}) {
  localStorage.setItem('token', 'old-token')
  localStorage.setItem(
    'user',
    JSON.stringify({ userId: 2, username: 'luru', realName: '妈妈', role: 'normal', ...user })
  )
  wrapper = mount(MobileMe, { attachTo: document.body, global: { plugins: [ElementPlus] } })
  await flushPromises()
  return wrapper
}

const cellByTitle = (title) =>
  wrapper.findAll('.cell').find((c) => c.find('.cell-title').text() === title)
const dlgBtn = (text) =>
  wrapper.findAll('.me-dialog button').find((b) => b.text().trim() === text)

beforeEach(() => {
  vi.clearAllMocks()
  localStorage.clear()
  updateProfile.mockImplementation(async (payload) => ({
    userId: 2,
    username: 'luru',
    role: 'normal',
    realName: payload.realName,
    avatar: payload.avatar
  }))
  changeMyPassword.mockResolvedValue({ token: 'new-token' })
  msgOk = vi.spyOn(ElMessage, 'success').mockImplementation(() => {})
  msgWarn = vi.spyOn(ElMessage, 'warning').mockImplementation(() => {})
  msgInfo = vi.spyOn(ElMessage, 'info').mockImplementation(() => {})
})

afterEach(() => {
  vi.restoreAllMocks()
  if (wrapper) wrapper.unmount()
  wrapper = null
  document.body.innerHTML = ''
  localStorage.clear()
})

describe('MobileMe 资料与入口', () => {
  it('写姓名、账号与角色中文，头像取姓名首字', async () => {
    await open()
    expect(wrapper.find('.profile .who h2').text()).toBe('妈妈')
    expect(wrapper.find('.chip').text()).toBe('录入')
    expect(wrapper.find('.chip').classes()).toContain('normal')
    expect(wrapper.find('.account').text()).toBe('luru')
    expect(wrapper.find('.big-avatar').text()).toBe('妈')
  })

  it('没填姓名：标题退回账号名，姓名那一格写「未填写」', async () => {
    await open({ realName: '' })
    expect(wrapper.find('.profile .who h2').text()).toBe('luru')
    expect(wrapper.find('.big-avatar').text()).toBe('l')
    expect(cellByTitle('我的姓名').find('.cell-extra').text()).toContain('未填写')
  })

  it('管理员才有备份、用户管理、操作日志这一组', async () => {
    await open()
    expect(cellByTitle('一键备份下载')).toBeUndefined()

    wrapper.unmount()
    await open({ role: 'admin' })
    expect(cellByTitle('一键备份下载')).toBeDefined()
    expect(cellByTitle('用户管理')).toBeDefined()
    expect(cellByTitle('操作日志')).toBeDefined()
  })

  it('退出登录：token 与账号一起清掉，回登录页', async () => {
    await open()
    await wrapper.find('.logout').trigger('click')
    expect(localStorage.getItem('token')).toBeNull()
    expect(localStorage.getItem('user')).toBeNull()
    expect(replaceSpy).toHaveBeenCalledWith('/login')
  })
})

describe('MobileMe 改姓名', () => {
  it('姓名空着：拦下来，不发请求', async () => {
    await open()
    await cellByTitle('我的姓名').trigger('click')
    await flushPromises()
    await wrapper.find('.me-dialog input').setValue('   ')
    await dlgBtn('保存').trigger('click')
    await flushPromises()
    expect(msgWarn).toHaveBeenCalledWith('姓名不能为空')
    expect(updateProfile).not.toHaveBeenCalled()
  })

  it('姓名没改：说一句没有改动就收起，不发请求', async () => {
    await open()
    await cellByTitle('我的姓名').trigger('click')
    await flushPromises()
    await dlgBtn('保存').trigger('click')
    await flushPromises()
    expect(msgInfo).toHaveBeenCalledWith('没有改动')
    expect(updateProfile).not.toHaveBeenCalled()
  })

  it('真改了：提交姓名并保留当前头像，界面跟着换', async () => {
    await open({ avatar: 'g3' })
    await cellByTitle('我的姓名').trigger('click')
    await flushPromises()
    await wrapper.find('.me-dialog input').setValue('妈妈（改）')
    await dlgBtn('保存').trigger('click')
    await flushPromises()
    expect(updateProfile).toHaveBeenCalledWith({ realName: '妈妈（改）', avatar: 'g3' })
    expect(wrapper.find('.profile .who h2').text()).toBe('妈妈（改）')
    expect(msgOk).toHaveBeenCalledWith('已保存')
  })
})

describe('MobileMe 改密码', () => {
  async function openPwd() {
    await cellByTitle('登录密码').trigger('click')
    await flushPromises()
  }
  const pwdInputs = () => wrapper.findAll('.me-dialog input')

  it('原密码空着先拦下；新密码空着也拦下', async () => {
    await open()
    await openPwd()
    await dlgBtn('保存').trigger('click')
    await flushPromises()
    expect(msgWarn).toHaveBeenCalledWith('请填原密码')

    await pwdInputs()[0].setValue('Old#12345678')
    await dlgBtn('保存').trigger('click')
    await flushPromises()
    expect(msgWarn).toHaveBeenCalledWith('请填新密码')
    expect(changeMyPassword).not.toHaveBeenCalled()
  })

  it('新密码不合规：逐条列出并按位置标红，保存置灰', async () => {
    await open()
    await openPwd()
    await pwdInputs()[1].setValue('aaaa1111')
    await flushPromises()
    expect(wrapper.findAll('.pwd-bad li').length).toBeGreaterThan(0)
    expect(wrapper.findAll('.pwd-pos .pos.bad').length).toBeGreaterThan(0)
    expect(dlgBtn('保存').attributes('disabled')).toBeDefined()
    expect(wrapper.find('.pwd-ok').exists()).toBe(false)
  })

  it('两次输入不一致：拦下不发请求', async () => {
    await open()
    await openPwd()
    await pwdInputs()[0].setValue('Old#12345678')
    await pwdInputs()[1].setValue('New#aB3cD5eF')
    await pwdInputs()[2].setValue('New#aB3cD5eFx')
    await flushPromises()
    await dlgBtn('保存').trigger('click')
    await flushPromises()
    expect(msgWarn).toHaveBeenCalledWith('两次输入的新密码不一样')
    expect(changeMyPassword).not.toHaveBeenCalled()
  })

  it('合规且一致：发请求，换掉 token 并清首登标记', async () => {
    await open({ mustChangePwd: true })
    await openPwd()
    await pwdInputs()[0].setValue('Old#12345678')
    await pwdInputs()[1].setValue('New#aB3cD5eF')
    await pwdInputs()[2].setValue('New#aB3cD5eF')
    await flushPromises()
    expect(wrapper.find('.pwd-ok').text()).toContain('强度符合要求')
    await dlgBtn('保存').trigger('click')
    await flushPromises()
    expect(changeMyPassword).toHaveBeenCalledWith({
      oldPassword: 'Old#12345678',
      newPassword: 'New#aB3cD5eF'
    })
    expect(localStorage.getItem('token')).toBe('new-token')
    expect(JSON.parse(localStorage.getItem('user')).mustChangePwd).toBe(false)
    expect(wrapper.find('.me-dialog').exists()).toBe(false)
    expect(msgOk).toHaveBeenCalledWith('密码已修改，其它登录的设备已下线')
  })
})
