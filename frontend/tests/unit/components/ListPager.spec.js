import { describe, it, expect, beforeEach, afterEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import ElementPlus, { ElPagination } from 'element-plus'
import ListPager from '../../../src/components/ListPager.vue'

/*
 * 分页条：桌面用 Element 的分页器，手机收成「上一页 · 第 x/y 页 · 下一页」。
 * 这里盯的是翻页算得对不对——页数进位、首末页按钮禁用、越界不发事件，
 * 以及手机点中间能直接跳页（跳页面板是 Teleport 到 body 的，要查 document）。
 */

let wrapper = null

function mountPager(props = {}) {
  wrapper = mount(ListPager, {
    props: { total: 41, pageNum: 1, pageSize: 20, ...props },
    attachTo: document.body,
    global: { plugins: [ElementPlus] }
  })
  return wrapper
}

function mobBtn(text) {
  return [...document.body.querySelectorAll('.mini-pager .pg-btn')].find(
    (b) => b.textContent.trim() === text
  )
}

beforeEach(() => {
  document.body.innerHTML = ''
})

afterEach(() => {
  if (wrapper) wrapper.unmount()
  wrapper = null
  document.body.innerHTML = ''
})

describe('ListPager 页数与边界', () => {
  it('41 条每页 20：算 3 页，手机那行写「第 1 / 3 页」', () => {
    const w = mountPager()
    expect(w.find('.pg-now').text().replace(/\s+/g, '')).toBe('第1/3页')
  })

  it('总数为 0 也算 1 页，不出现第 0 页', () => {
    const w = mountPager({ total: 0 })
    expect(w.find('.pg-now').text().replace(/\s+/g, '')).toBe('第1/1页')
  })

  it('第一页「上一页」禁用，点它不发翻页事件', async () => {
    mountPager()
    const prev = mobBtn('上一页')
    expect(prev.disabled).toBe(true)
    prev.click()
    await flushPromises()
    expect(wrapper.emitted('update:pageNum')).toBeUndefined()
  })

  it('最后一页「下一页」禁用，点它不发翻页事件', async () => {
    mountPager({ pageNum: 3 })
    const next = mobBtn('下一页')
    expect(next.disabled).toBe(true)
    next.click()
    await flushPromises()
    expect(wrapper.emitted('update:pageNum')).toBeUndefined()
  })

  it('中间页点「下一页」：发 update:pageNum 与 current-change', async () => {
    mountPager({ pageNum: 1 })
    mobBtn('下一页').click()
    await flushPromises()
    expect(wrapper.emitted('update:pageNum')).toEqual([[2]])
    expect(wrapper.emitted('current-change')).toEqual([[2]])
  })
})

describe('ListPager 跳页面板', () => {
  it('点中间打开面板：格数等于总页数，当前页高亮', async () => {
    mountPager({ pageNum: 2 })
    document.body.querySelector('.pg-now').click()
    await flushPromises()
    const cells = [...document.body.querySelectorAll('.pg-cell')]
    expect(cells.map((c) => c.textContent.trim())).toEqual(['1', '2', '3'])
    expect(document.body.querySelector('.pg-cell.on').textContent.trim()).toBe('2')
  })

  it('点目标页：发一次翻页事件并关掉面板', async () => {
    mountPager({ pageNum: 1 })
    document.body.querySelector('.pg-now').click()
    await flushPromises()
    document.body.querySelectorAll('.pg-cell')[2].click()
    await flushPromises()
    expect(wrapper.emitted('update:pageNum')).toEqual([[3]])
    expect(document.body.querySelector('.pg-mask')).toBeNull()
  })
})

describe('ListPager 与 Element 分页器的接线', () => {
  it('桌面分页器照转条数候选、总数、每页条数，改每页条数回传两个事件', async () => {
    const w = mountPager({ pageSizes: [10, 20, 50] })
    const pg = w.findComponent(ElPagination)
    expect(pg.props('total')).toBe(41)
    expect(pg.props('pageSize')).toBe(20)
    expect(pg.props('pageSizes')).toEqual([10, 20, 50])
    await pg.vm.$emit('update:page-size', 50)
    expect(w.emitted('update:pageSize')).toEqual([[50]])
    expect(w.emitted('size-change')).toEqual([[50]])
  })
})
