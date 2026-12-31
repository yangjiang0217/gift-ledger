import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import Logs from '../../../src/views/Logs.vue'

/*
 * 日志页：两个标签各查各的表——业务操作在 op_log（随备份留档），
 * 登录记录在 auth_log（只在本机，不进备份）。
 * 这页要盯住：标签切换清筛选、动作下拉只列本类动作、时间拆成日期与时刻、空态文案分两种。
 */

vi.mock('../../../src/api/log', () => ({
  listLogs: vi.fn(),
  listAuthLogs: vi.fn()
}))
vi.mock('../../../src/utils/pageTitle', () => ({
  setPageTitle: vi.fn(),
  clearPageTitle: vi.fn(),
  pageTitleOverride: { value: '' }
}))

import { listLogs, listAuthLogs } from '../../../src/api/log'
import { setPageTitle } from '../../../src/utils/pageTitle'

const bizRows = [
  {
    id: 12,
    action: 'RECORD_UPDATE',
    username: 'luru',
    realName: '妈妈',
    createdAt: '2026-12-25T09:30:05',
    result: 1,
    detail: '记录#15「李四 · 2026-02-01 · 结婚」：金额 500.00→800.00',
    ip: '192.168.1.20'
  },
  {
    id: 11,
    action: 'USER_DISABLE',
    username: 'admin',
    realName: '爸爸',
    createdAt: '2026-12-24T21:05:00',
    result: 0,
    detail: '停用账号「小姨」失败',
    ip: ''
  }
]

const authRows = [
  {
    id: 3,
    action: 'AUTH_LOGIN_FAIL',
    username: 'zhidu',
    realName: '小姨',
    createdAt: '2026-12-26T08:00:00',
    result: 0,
    detail: '密码不对',
    ip: '192.168.1.33'
  }
]

let wrapper = null

async function open() {
  localStorage.setItem('token', 'x')
  wrapper = mount(Logs, { attachTo: document.body, global: { plugins: [ElementPlus] } })
  await flushPromises()
  return wrapper
}

/* 下拉选项要等点开才渲染进 DOM，这里直接读组件上那组选项，测的是「给哪些动作」而不是渲染时机 */
const optionLabels = () => wrapper.vm.actionOptions.map((a) => a.label)
const tabOf = (text) => wrapper.findAll('.log-tabs button').find((b) => b.text() === text)

beforeEach(() => {
  vi.clearAllMocks()
  localStorage.clear()
  listLogs.mockResolvedValue({ records: bizRows, total: 2 })
  listAuthLogs.mockResolvedValue({ records: authRows, total: 1 })
})

afterEach(() => {
  if (wrapper) wrapper.unmount()
  wrapper = null
  document.body.innerHTML = ''
})

describe('日志页 业务操作标签', () => {
  it('默认进来查业务表，动作下拉里没有登录那三类', async () => {
    await open()
    expect(listLogs).toHaveBeenCalledTimes(1)
    expect(listAuthLogs).not.toHaveBeenCalled()
    expect(wrapper.find('.page-title').text()).toBe('操作日志')
    const labels = optionLabels()
    expect(labels).toContain('修改往来')
    expect(labels).not.toContain('登录成功')
    expect(labels).not.toContain('登录失败')
    // 往来现在只作废不删除，筛选里不再给这一项
    expect(labels).not.toContain('删除往来（旧）')
  })

  it('每条按动作写中文、时间拆成时刻与日期、失败的单独标出来', async () => {
    await open()
    const rows = wrapper.findAll('.log-row')
    expect(rows).toHaveLength(2)
    expect(rows[0].find('.act').text()).toBe('修改往来')
    expect(rows[0].find('.act').classes()).toContain('tone-record')
    expect(rows[0].find('.t').text()).toBe('09:30:05')
    expect(rows[0].find('.d').text()).toBe('2026-12-25')
    expect(rows[0].find('.detail').text()).toContain('500.00→800.00')

    const failed = rows[1]
    expect(failed.classes()).toContain('failed')
    expect(failed.find('.fail-tag').text()).toBe('失败')
    expect(failed.find('.act').classes()).toContain('tone-user')
    // 没 IP 的那条不占一列空白
    expect(failed.find('.log-ip').exists()).toBe(false)
    expect(rows[0].find('.log-ip').text()).toBe('192.168.1.20')
  })

  it('标签右侧写条数，业务表不提「不进备份」', async () => {
    await open()
    expect(wrapper.find('.log-meta').text()).toBe('共 2 条')
  })
})

describe('日志页 登录记录标签', () => {
  it('切过去只查登录表，标题与说明跟着换，条数旁写「不进备份」', async () => {
    await open()
    await tabOf('登录记录').trigger('click')
    await flushPromises()
    expect(listAuthLogs).toHaveBeenCalledTimes(1)
    expect(wrapper.find('.page-title').text()).toBe('登录记录')
    expect(wrapper.find('.page-sub').text()).toContain('不进备份包')
    expect(wrapper.find('.log-meta').text()).toBe('共 1 条 · 不进备份')
    expect(setPageTitle).toHaveBeenLastCalledWith('登录记录')
  })

  it('登录标签的动作下拉只有登录三类，登录失败给的是告警色', async () => {
    await open()
    await tabOf('登录记录').trigger('click')
    await flushPromises()
    const labels = optionLabels()
    expect(labels).toEqual(['登录成功', '登录失败', '登录锁定'])
    expect(wrapper.find('.log-row .act').text()).toBe('登录失败')
    expect(wrapper.find('.log-row .act').classes()).toContain('tone-bad')
  })

  it('换标签会把上一个表的动作筛选清掉，免得留着一个查不到的码', async () => {
    await open()
    const select = wrapper.findComponent({ name: 'ElSelect' })
    select.vm.$emit('update:modelValue', 'RECORD_UPDATE')
    await flushPromises()
    await tabOf('登录记录').trigger('click')
    await flushPromises()
    expect(wrapper.vm.query?.action ?? '').toBe('')
    expect(listAuthLogs.mock.calls[0][0].action).toBe('')
  })
})

describe('日志页 空列表', () => {
  it('本来就没有：说的是从现在起每步都留痕', async () => {
    listLogs.mockResolvedValue({ records: [], total: 0 })
    await open()
    expect(wrapper.find('.empty').text()).toBe('还没有操作记录，从现在起每一步都会留痕')
    expect(wrapper.find('.pager-row').exists()).toBe(false)
  })

  it('筛过了还没命中：说的是换个条件，别让人以为日志被清了', async () => {
    listLogs.mockResolvedValue({ records: [], total: 0 })
    await open()
    await wrapper.find('.f-key input').setValue('王')
    await wrapper.findAll('.filters button').at(-1).trigger('click')
    await flushPromises()
    expect(wrapper.find('.empty').text()).toBe('没有符合条件的记录，换个条件试试')
  })

  it('登录标签空着时文案换成登录那条，不复用业务的说法', async () => {
    listAuthLogs.mockResolvedValue({ records: [], total: 0 })
    await open()
    await tabOf('登录记录').trigger('click')
    await flushPromises()
    expect(wrapper.find('.empty').text()).toContain('还没有登录记录')
  })
})
