import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import ElementPlus, { ElMessage } from 'element-plus'

/*
 * 登录页：密码只收可见英文字符、失败原地给原因、成功后按 mustChangePwd 分流、
 * 回跳只认站内单斜杠路径。这些都在组件里做，纯逻辑单测覆盖不到，所以挂起来测。
 */

const { router, route } = vi.hoisted(() => ({
  router: { replace: vi.fn() },
  route: { query: {} }
}))

vi.mock('vue-router', () => ({
  useRouter: () => router,
  useRoute: () => route
}))

vi.mock('../../../src/api/auth', () => ({
  login: vi.fn()
}))

vi.mock('../../../src/mock/demoAdapter', () => ({ DEMO_MODE: false }))

import Login from '../../../src/views/Login.vue'
import { login } from '../../../src/api/auth'

let wrapper = null
let msgWarn = null
let msgErr = null

async function open() {
  wrapper = mount(Login, { attachTo: document.body, global: { plugins: [ElementPlus] } })
  await flushPromises()
  return wrapper
}

const userInput = () => wrapper.findAll('input')[0]
const pwdInput = () => wrapper.findAll('input')[1]
const loginBtn = () => wrapper.find('.login-btn')

beforeEach(() => {
  vi.clearAllMocks()
  localStorage.clear()
  route.query = {}
  msgWarn = vi.spyOn(ElMessage, 'warning').mockImplementation(() => {})
  msgErr = vi.spyOn(ElMessage, 'error').mockImplementation(() => {})
})

afterEach(() => {
  vi.restoreAllMocks()
  if (wrapper) wrapper.unmount()
  wrapper = null
  localStorage.clear()
})

describe('Login 输密码', () => {
  it('空账号密码就点登录：提示补齐，不发请求', async () => {
    await open()
    await loginBtn().trigger('click')
    await flushPromises()
    expect(msgWarn).toHaveBeenCalledWith('请输入账号和密码')
    expect(login).not.toHaveBeenCalled()
  })

  it('中文、空格、全角打不进密码框：当场去掉并提示，省得提交完才看到密码错', async () => {
    await open()
    await pwdInput().setValue('abc中文 123')
    await flushPromises()
    expect(pwdInput().element.value).toBe('abc123')
    expect(msgWarn).toHaveBeenCalledWith(
      '密码只能用英文字母、数字和英文符号，中文、空格和全角符号打不进去'
    )
  })
})

describe('Login 登录成功后的去向', () => {
  it('初始密码或刚被重置：直接送改密码页，不先给看账本', async () => {
    login.mockResolvedValueOnce({ token: 'tk', username: 'admin', realName: '管理员', mustChangePwd: true })
    await open()
    await userInput().setValue('admin')
    await pwdInput().setValue('Init#2027pass')
    await loginBtn().trigger('click')
    await flushPromises()
    expect(localStorage.getItem('token')).toBe('tk')
    expect(JSON.parse(localStorage.getItem('user')).mustChangePwd).toBe(true)
    expect(router.replace).toHaveBeenCalledWith('/first-change')
  })

  it('普通登录回原来想去的站内页', async () => {
    login.mockResolvedValueOnce({ token: 'tk', username: 'admin', realName: '管理员' })
    route.query = { redirect: '/records?x=1' }
    await open()
    await userInput().setValue('admin')
    await pwdInput().setValue('Ab3#kx9mQv7')
    await loginBtn().trigger('click')
    await flushPromises()
    expect(router.replace).toHaveBeenCalledWith('/records?x=1')
  })

  it('回跳地址指向站外（//evil.com）：不跟着走，回首页', async () => {
    login.mockResolvedValueOnce({ token: 'tk', username: 'admin' })
    route.query = { redirect: '//evil.com/x' }
    await open()
    await userInput().setValue('admin')
    await pwdInput().setValue('Ab3#kx9mQv7')
    await loginBtn().trigger('click')
    await flushPromises()
    expect(router.replace).toHaveBeenCalledWith('/')
  })
})

describe('Login 登录失败', () => {
  it('后端说「账号或密码错误」：原地弹原话，不跳页、按钮不卡在加载中', async () => {
    login.mockRejectedValueOnce(new Error('账号或密码错误'))
    await open()
    await userInput().setValue('admin')
    await pwdInput().setValue('Ab3#kx9mQv7')
    await loginBtn().trigger('click')
    await flushPromises()
    expect(msgErr).toHaveBeenCalledWith('账号或密码错误')
    expect(router.replace).not.toHaveBeenCalled()
    expect(localStorage.getItem('token')).toBeNull()
    expect(loginBtn().classes()).not.toContain('is-loading')
  })

  it('后端没说原因：兜底提示，不把空白丢给人', async () => {
    login.mockRejectedValueOnce(new Error(''))
    await open()
    await userInput().setValue('admin')
    await pwdInput().setValue('Ab3#kx9mQv7')
    await loginBtn().trigger('click')
    await flushPromises()
    expect(msgErr).toHaveBeenCalledWith('登录失败，请稍后再试')
  })
})
