import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import ElementPlus, { ElMessage } from 'element-plus'

/*
 * 首登强制改密页：初始口令只能用来改密码，改完才放行。
 * 这里盯三件事——口令规则在页面上真拦得住、改成功后标记与 token 落对、
 * 「换个账号登录」把本地登录态清干净。
 */

const { router } = vi.hoisted(() => ({ router: { replace: vi.fn() } }))

vi.mock('vue-router', () => ({ useRouter: () => router }))

vi.mock('../../../src/api/user', () => ({
  changeMyPassword: vi.fn()
}))

import FirstChangePassword from '../../../src/views/FirstChangePassword.vue'
import { changeMyPassword } from '../../../src/api/user'

const STRONG = 'Kx7#mQ2$vL9w'

let wrapper = null
let msgWarn = null
let msgOk = null
let msgErr = null

async function open(user = { username: 'luru', realName: '妈妈', mustChangePwd: true }) {
  localStorage.setItem('user', JSON.stringify(user))
  wrapper = mount(FirstChangePassword, { attachTo: document.body, global: { plugins: [ElementPlus] } })
  await flushPromises()
  return wrapper
}

const inputs = () => wrapper.findAll('input')
const saveBtn = () => wrapper.find('.save-btn')

beforeEach(() => {
  vi.clearAllMocks()
  localStorage.clear()
  msgWarn = vi.spyOn(ElMessage, 'warning').mockImplementation(() => {})
  msgOk = vi.spyOn(ElMessage, 'success').mockImplementation(() => {})
  msgErr = vi.spyOn(ElMessage, 'error').mockImplementation(() => {})
})

afterEach(() => {
  vi.restoreAllMocks()
  if (wrapper) wrapper.unmount()
  wrapper = null
  localStorage.clear()
})

describe('FirstChangePassword 规则拦截', () => {
  it('刚进来就把规矩说清；空口令本身不合格，按钮先置灰', async () => {
    await open()
    expect(wrapper.find('.note').text()).toContain('12-64 位')
    // 空串过不了长度规则，所以一进来按钮就是灰的，不是等填了才拦
    expect(saveBtn().attributes('disabled')).toBeDefined()
    await saveBtn().trigger('click')
    await flushPromises()
    expect(changeMyPassword).not.toHaveBeenCalled()
  })

  it('新密码含键盘连排：逐条列出违规、标出位置、按钮置灰', async () => {
    await open()
    await inputs()[1].setValue('Kx7#mQ2$vL9wqwert')
    await flushPromises()
    expect(wrapper.findAll('.bad li').length).toBeGreaterThan(0)
    expect(wrapper.findAll('.pos-row .pos.on').length).toBeGreaterThanOrEqual(3)
    expect(saveBtn().attributes('disabled')).toBeDefined()
  })

  it('够强的密码：显示「够强可以用」，违规区不出现', async () => {
    await open()
    await inputs()[1].setValue(STRONG)
    await flushPromises()
    expect(wrapper.find('.ok').text()).toContain('够强')
    expect(wrapper.find('.bad').exists()).toBe(false)
  })

  it('中文打不进密码框：当场去掉并提示', async () => {
    await open()
    await inputs()[0].setValue('初始密码中文')
    await flushPromises()
    expect(inputs()[0].element.value).toBe('')
    expect(msgWarn).toHaveBeenCalledWith(
      '密码只能用英文字母、数字和英文符号，中文、空格和全角符号打不进去'
    )
  })
})

describe('FirstChangePassword 保存', () => {
  it('没填现在的密码：提示后不发请求', async () => {
    await open()
    await inputs()[1].setValue(STRONG)
    await inputs()[2].setValue(STRONG)
    await saveBtn().trigger('click')
    await flushPromises()
    expect(msgWarn).toHaveBeenCalledWith('请填现在的密码')
    expect(changeMyPassword).not.toHaveBeenCalled()
  })

  it('两次不一致：提示后不发请求', async () => {
    await open()
    await inputs()[0].setValue('Old#2027init')
    await inputs()[1].setValue(STRONG)
    await inputs()[2].setValue(STRONG + 'z')
    await saveBtn().trigger('click')
    await flushPromises()
    expect(msgWarn).toHaveBeenCalledWith('两次输入的新密码不一样')
    expect(changeMyPassword).not.toHaveBeenCalled()
  })

  it('新密码与现在的密码一样：拦下，别让人白改一遍', async () => {
    await open()
    await inputs()[0].setValue(STRONG)
    await inputs()[1].setValue(STRONG)
    await inputs()[2].setValue(STRONG)
    await saveBtn().trigger('click')
    await flushPromises()
    expect(msgWarn).toHaveBeenCalledWith('新密码不能和现在的密码一样')
    expect(changeMyPassword).not.toHaveBeenCalled()
  })

  it('改成功：换 token、清掉首登标记、提示并进账本', async () => {
    changeMyPassword.mockResolvedValueOnce({ token: 'fresh-token' })
    localStorage.setItem('token', 'init-token')
    await open()
    await inputs()[0].setValue('Old#2027init')
    await inputs()[1].setValue(STRONG)
    await inputs()[2].setValue(STRONG)
    await saveBtn().trigger('click')
    await flushPromises()
    expect(changeMyPassword).toHaveBeenCalledWith({ oldPassword: 'Old#2027init', newPassword: STRONG })
    expect(localStorage.getItem('token')).toBe('fresh-token')
    expect(JSON.parse(localStorage.getItem('user')).mustChangePwd).toBe(false)
    expect(msgOk).toHaveBeenCalledWith('密码已修改，可以用了')
    expect(router.replace).toHaveBeenCalledWith('/')
  })

  it('后端退回原因（原密码不对）：原话留在页面上', async () => {
    changeMyPassword.mockRejectedValueOnce(new Error('原密码不正确'))
    await open()
    await inputs()[0].setValue('Old#2027init')
    await inputs()[1].setValue(STRONG)
    await inputs()[2].setValue(STRONG)
    await saveBtn().trigger('click')
    await flushPromises()
    expect(msgErr).toHaveBeenCalledWith('原密码不正确')
    expect(router.replace).not.toHaveBeenCalled()
    expect(JSON.parse(localStorage.getItem('user')).mustChangePwd).toBe(true)
  })
})

describe('FirstChangePassword 换账号', () => {
  it('点「换个账号登录」：清掉本地登录态并回登录页', async () => {
    localStorage.setItem('token', 'init-token')
    await open()
    await wrapper.find('.foot a').trigger('click')
    await flushPromises()
    expect(localStorage.getItem('token')).toBeNull()
    expect(localStorage.getItem('user')).toBeNull()
    expect(router.replace).toHaveBeenCalledWith('/login')
  })
})
