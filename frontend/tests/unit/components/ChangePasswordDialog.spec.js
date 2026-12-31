import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import ElementPlus, { ElMessage } from 'element-plus'
import ChangePasswordDialog from '../../../src/components/ChangePasswordDialog.vue'

/*
 * 改密码弹窗：边输边校验，违规只给规则与位置、绝不回显密码片段。
 * 口令规则本身在 tests/unit/passwordPolicy.spec.js 里验，这里验组件把规则接对了没有。
 */

vi.mock('../../../src/api/user', () => ({
  changeMyPassword: vi.fn(() => Promise.resolve({ token: 'new-token' }))
}))

import { changeMyPassword } from '../../../src/api/user'

const STRONG = 'Kx7#mQ2$vL9w'
/* 尾巴挂一串键盘连排（qwert），用来验「标红位置但不回显字符」 */
const HAS_KEYBOARD_RUN = 'Kx7#mQ2$vL9wqwert'

let wrapper = null

async function open(user = { username: 'admin', realName: '管理员' }) {
  localStorage.setItem('user', JSON.stringify(user))
  wrapper = mount(ChangePasswordDialog, {
    props: { modelValue: true },
    attachTo: document.body,
    global: { plugins: [ElementPlus] }
  })
  await flushPromises()
  return wrapper
}

const inputs = () => wrapper.findAll('input')
const saveBtn = () => wrapper.findAll('button').find((b) => b.text().trim() === '保存')

let msgWarn = null
let msgOk = null

beforeEach(() => {
  vi.clearAllMocks()
  localStorage.clear()
  msgWarn = vi.spyOn(ElMessage, 'warning').mockImplementation(() => {})
  msgOk = vi.spyOn(ElMessage, 'success').mockImplementation(() => {})
})

afterEach(() => {
  vi.restoreAllMocks()
  if (wrapper) wrapper.unmount()
  wrapper = null
  localStorage.clear()
})

describe('ChangePasswordDialog 规则提示', () => {
  it('刚打开：只给规则说明，没有违规项，保存不禁用', async () => {
    await open()
    expect(wrapper.find('.pwd-note').text()).toContain('12-64 位')
    expect(wrapper.find('.pwd-bad').exists()).toBe(false)
    expect(saveBtn().attributes('disabled')).toBeUndefined()
  })

  it('输到合规口令：直接显示「强度符合要求」，不列违规项', async () => {
    await open()
    await inputs()[1].setValue(STRONG)
    await flushPromises()
    expect(wrapper.find('.pwd-ok').text()).toContain('强度符合要求')
    expect(wrapper.find('.pwd-bad').exists()).toBe(false)
  })

  it('口令里有一段键盘连排：列出违规、标红对应位、保存置灰', async () => {
    await open()
    await inputs()[1].setValue(HAS_KEYBOARD_RUN)
    await flushPromises()
    expect(wrapper.findAll('.pwd-bad li').length).toBeGreaterThan(0)
    expect(saveBtn().attributes('disabled')).toBeDefined()
    const pos = wrapper.findAll('.pwd-pos .pos')
    expect(pos).toHaveLength(HAS_KEYBOARD_RUN.length)
    const badPos = wrapper.findAll('.pwd-pos .pos.bad')
    expect(badPos.length).toBeGreaterThanOrEqual(3)
    // 位置条只有序号，任何一位都不带字符
    badPos.forEach((p) => expect(p.text()).toMatch(/^\d+$/))
  })

  it('违规提示不回显密码片段：整屏文字里找不到那串连排', async () => {
    await open()
    await inputs()[1].setValue(HAS_KEYBOARD_RUN)
    await flushPromises()
    expect(wrapper.text()).not.toContain('qwert')
    expect(wrapper.text()).not.toContain('Qwert')
  })

  it('口令等于自己的账号名：判为违规并拦住保存', async () => {
    await open({ username: 'zhangsan1234', realName: '张三' })
    await inputs()[1].setValue('zhangsan1234')
    await flushPromises()
    expect(wrapper.findAll('.pwd-bad li').length).toBeGreaterThan(0)
    expect(saveBtn().attributes('disabled')).toBeDefined()
  })
})

describe('ChangePasswordDialog 保存', () => {
  it('没填原密码：提示后不发请求', async () => {
    await open()
    await inputs()[1].setValue(STRONG)
    await inputs()[2].setValue(STRONG)
    await saveBtn().trigger('click')
    await flushPromises()
    expect(msgWarn).toHaveBeenCalledWith('请填原密码')
    expect(changeMyPassword).not.toHaveBeenCalled()
  })

  it('两次新密码不一致：提示后不发请求', async () => {
    await open()
    await inputs()[0].setValue('oldpass-123')
    await inputs()[1].setValue(STRONG)
    await inputs()[2].setValue(STRONG + 'x')
    await saveBtn().trigger('click')
    await flushPromises()
    expect(msgWarn).toHaveBeenCalledWith('两次输入的新密码不一样')
    expect(changeMyPassword).not.toHaveBeenCalled()
  })

  it('改成功：换掉本地 token、清掉首登改密标记、关窗并提示', async () => {
    localStorage.setItem('token', 'old-token')
    await open({ username: 'admin', realName: '管理员', mustChangePwd: true })
    await inputs()[0].setValue('oldpass-123')
    await inputs()[1].setValue(STRONG)
    await inputs()[2].setValue(STRONG)
    await saveBtn().trigger('click')
    await flushPromises()
    expect(changeMyPassword).toHaveBeenCalledWith({ oldPassword: 'oldpass-123', newPassword: STRONG })
    expect(localStorage.getItem('token')).toBe('new-token')
    expect(JSON.parse(localStorage.getItem('user')).mustChangePwd).toBe(false)
    expect(wrapper.emitted('update:modelValue').at(-1)).toEqual([false])
    expect(msgOk).toHaveBeenCalledWith('密码已修改，其它登录的设备已下线')
  })
})

describe('ChangePasswordDialog 开合', () => {
  it('再打开一次：上一次输的密码不会留在框里', async () => {
    wrapper = mount(ChangePasswordDialog, {
      props: { modelValue: false },
      attachTo: document.body,
      global: { plugins: [ElementPlus] }
    })
    await wrapper.setProps({ modelValue: true })
    await flushPromises()
    await inputs()[1].setValue(STRONG)
    await wrapper.setProps({ modelValue: false })
    await wrapper.setProps({ modelValue: true })
    await flushPromises()
    expect(inputs()[1].element.value).toBe('')
  })
})
