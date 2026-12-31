import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import Layout from '../../../src/views/Layout.vue'

/*
 * 两套外壳：电脑端是侧栏 + 顶栏，手机端是顶栏 + 底部 Tab。
 * 这页要盯住：只读账号看不到记账/备份/管理入口、底栏中间按钮按角色出现、
 * 借还与用户管理各自归到哪个 Tab 高亮、二级页顶栏给返回而不是品牌名。
 */

let currentPath = '/stats'
const replaceSpy = vi.fn()

/* 只替掉 useRoute / useRouter，其余（createRouter 等）照原样：
   api/request.js 会 import 真 router，整个 mock 掉会让它缺 createWebHistory */
vi.mock('vue-router', async (importOriginal) => {
  const actual = await importOriginal()
  return {
    ...actual,
    useRoute: () => ({ get path() { return currentPath }, meta: { title: '用户管理' }, query: {} }),
    useRouter: () => ({ replace: replaceSpy, push: vi.fn() })
  }
})
vi.mock('../../../src/composables/useBackup', async () => {
  const { ref } = await import('vue')
  return { useBackup: () => ({ backuping: ref(false), backupNow: vi.fn() }) }
})
vi.mock('../../../src/api/auth', () => ({
  getCurrentUser: vi.fn().mockResolvedValue(null),
  keepAlive: vi.fn().mockResolvedValue(null)
}))

let wrapper = null

/* 视口宽度决定渲染哪套外壳；happy-dom 不做真实布局，这里把两处判断一起替换掉 */
function setViewport(width) {
  Object.defineProperty(window, 'innerWidth', { value: width, configurable: true, writable: true })
  window.matchMedia = (query) => ({
    matches: width <= 768 && query.includes('768'),
    media: query,
    addEventListener: () => {},
    removeEventListener: () => {},
    addListener: () => {},
    removeListener: () => {}
  })
}

async function open({ role = 'admin', user = {}, path = '/stats', width = 1024 } = {}) {
  currentPath = path
  setViewport(width)
  localStorage.setItem('token', 'x')
  localStorage.setItem(
    'user',
    JSON.stringify({ userId: 1, role, username: 'luru', ...user })
  )
  wrapper = mount(Layout, {
    attachTo: document.body,
    global: {
      plugins: [ElementPlus],
      stubs: {
        RouterLink: { template: '<a class="nav-item"><slot /></a>' },
        RouterView: { template: '<div class="view-stub" />' },
        RecordDialog: true,
        ChangePasswordDialog: true
      }
    }
  })
  await flushPromises()
  return wrapper
}

beforeEach(() => {
  vi.clearAllMocks()
  localStorage.clear()
})

afterEach(() => {
  if (wrapper) wrapper.unmount()
  wrapper = null
  document.body.innerHTML = ''
  localStorage.clear()
  document.body.classList.remove('app-shell')
})

describe('Layout 电脑外壳', () => {
  it('管理员：侧栏多出用户管理与操作日志，顶栏有记一笔与备份', async () => {
    await open({ role: 'admin' })
    expect(wrapper.find('.shell').exists()).toBe(true)
    const labels = wrapper.findAll('.nav .nav-item .label').map((e) => e.text())
    expect(labels).toEqual(['统计汇总', '往来记录', '借还', '往来对象', '用户管理', '操作日志'])
    expect(wrapper.find('.quick-add').exists()).toBe(true)
    expect(wrapper.find('.backup-btn').exists()).toBe(true)
  })

  it('录入账号：没有用户管理与操作日志，也不能备份', async () => {
    await open({ role: 'normal' })
    const labels = wrapper.findAll('.nav .nav-item .label').map((e) => e.text())
    expect(labels).not.toContain('用户管理')
    expect(labels).not.toContain('操作日志')
    expect(wrapper.find('.backup-btn').exists()).toBe(false)
    // 录入能记账
    expect(wrapper.find('.quick-add').exists()).toBe(true)
  })

  it('只读账号：连记一笔都不出现', async () => {
    await open({ role: 'viewer' })
    expect(wrapper.find('.quick-add').exists()).toBe(false)
    expect(wrapper.find('.backup-btn').exists()).toBe(false)
  })

  it('右上角写姓名与角色；没填姓名时退回账号名，头像取首字', async () => {
    await open({ role: 'normal', user: { realName: '妈妈' } })
    expect(wrapper.find('.who .nick').text()).toBe('妈妈')
    expect(wrapper.find('.avatar').text()).toBe('妈')

    wrapper.unmount()
    await open({ role: 'normal', user: { realName: '', username: 'luru' } })
    expect(wrapper.find('.who .nick').text()).toBe('luru')
    expect(wrapper.find('.avatar').text()).toBe('l')
  })

  it('顶栏标题用当前页的名字：从「我的」点进用户管理时写「用户管理」', async () => {
    await open({ role: 'admin', path: '/users' })
    expect(wrapper.find('.top-title').text()).toBe('用户管理')
  })
})

describe('Layout 手机外壳', () => {
  it('底栏四格，中间是凸起的记一笔；只读账号连中间按钮带 no-add', async () => {
    await open({ role: 'admin', width: 375 })
    expect(wrapper.find('.app').exists()).toBe(true)
    const labels = wrapper.findAll('.tabbar .tab .tlabel').map((e) => e.text())
    expect(labels).toEqual(['概览', '记录', '对象', '我的'])
    expect(wrapper.find('.tab-add').exists()).toBe(true)
    expect(wrapper.find('.tabbar').classes()).not.toContain('no-add')

    wrapper.unmount()
    await open({ role: 'viewer', width: 375 })
    expect(wrapper.find('.tab-add').exists()).toBe(false)
    expect(wrapper.find('.tabbar').classes()).toContain('no-add')
  })

  it('借还归到「记录」、用户管理归到「我的」，点进去底栏不另开一格', async () => {
    await open({ role: 'admin', width: 375, path: '/debts' })
    const activeAt = () =>
      wrapper.findAll('.tabbar .tab').filter((t) => t.classes().includes('active'))
        .map((t) => t.find('.tlabel').text())
    expect(activeAt()).toEqual(['记录'])

    wrapper.unmount()
    await open({ role: 'admin', width: 375, path: '/users' })
    expect(activeAt()).toEqual(['我的'])
  })

  it('二级页顶栏给返回（写上级页名），一级页给品牌名', async () => {
    await open({ role: 'admin', width: 375, path: '/users' })
    expect(wrapper.find('.appbar .back').exists()).toBe(true)
    expect(wrapper.find('.app-brand').exists()).toBe(false)
    await wrapper.find('.appbar .back').trigger('click')
    expect(replaceSpy).toHaveBeenCalledWith('/me')

    wrapper.unmount()
    await open({ role: 'admin', width: 375, path: '/records' })
    expect(wrapper.find('.app-brand').exists()).toBe(true)
    expect(wrapper.find('.appbar .back').exists()).toBe(false)
  })

  it('列表页锁住页面滚动，统计页不锁', async () => {
    await open({ role: 'admin', width: 375, path: '/records' })
    expect(wrapper.find('.app-main').classes()).toContain('no-scroll')

    wrapper.unmount()
    await open({ role: 'admin', width: 375, path: '/stats' })
    expect(wrapper.find('.app-main').classes()).not.toContain('no-scroll')
  })

  it('手机外壳会给 body 挂 app-shell，卸掉时摘干净', async () => {
    await open({ role: 'admin', width: 375 })
    expect(document.body.classList.contains('app-shell')).toBe(true)
    wrapper.unmount()
    wrapper = null
    expect(document.body.classList.contains('app-shell')).toBe(false)
  })
})
