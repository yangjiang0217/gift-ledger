import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import ElementPlus, { ElMessage } from 'element-plus'
import RecordImportDialog from '../../../src/components/RecordImportDialog.vue'

/*
 * 导入 Excel 的预检：整批校验不过就一条都不写，结果要如实报出
 * 「多少行要改」「新建/复用了几个对象」，选文件时还得先挡住格式与大小。
 */

vi.mock('../../../src/api/record', () => ({
  importRecords: vi.fn()
}))

import { importRecords } from '../../../src/api/record'

let wrapper = null
let msgOk = null
let msgWarn = null
let msgErr = null

async function open() {
  wrapper = mount(RecordImportDialog, {
    props: { modelValue: true },
    attachTo: document.body,
    global: { plugins: [ElementPlus] }
  })
  await flushPromises()
  return wrapper
}

const fileInput = () => wrapper.find('input[type=file]')
const importBtn = () =>
  wrapper.findAll('button').find((b) => b.text().trim() === '开始导入')

/* happy-dom 里给 input.files 赋值要走 defineProperty，再手动触发 change */
function makeFile(name, size = 1024) {
  const f = new File(['x'], name)
  Object.defineProperty(f, 'size', { value: size })
  return f
}

async function pick(file) {
  Object.defineProperty(fileInput().element, 'files', { value: [file], configurable: true })
  await fileInput().trigger('change')
  await flushPromises()
}

const aborted = {
  aborted: true,
  totalRows: 3,
  createdRecords: 0,
  createdContacts: 0,
  reusedContacts: 0,
  failedRows: 2,
  duplicateRows: 1,
  failures: [
    { rowNo: 2, message: '日期格式不对' },
    { rowNo: 3, message: '跟已有记录重复（同一对象、同一天、同一事由）' }
  ]
}

beforeEach(() => {
  vi.clearAllMocks()
  msgOk = vi.spyOn(ElMessage, 'success').mockImplementation(() => {})
  msgWarn = vi.spyOn(ElMessage, 'warning').mockImplementation(() => {})
  msgErr = vi.spyOn(ElMessage, 'error').mockImplementation(() => {})
})

afterEach(() => {
  vi.restoreAllMocks()
  if (wrapper) wrapper.unmount()
  wrapper = null
  document.body.innerHTML = ''
})

describe('RecordImportDialog 选文件', () => {
  it('没选文件时「开始导入」置灰', async () => {
    await open()
    expect(importBtn().attributes('disabled')).toBeDefined()
  })

  it('选到 .txt：当场退回并说清只收 xlsx/xls，不留文件名', async () => {
    await open()
    await pick(makeFile('记录.txt'))
    expect(msgErr).toHaveBeenCalledWith('只支持 .xlsx 或 .xls 文件')
    expect(wrapper.find('.file-name').exists()).toBe(false)
    expect(importBtn().attributes('disabled')).toBeDefined()
  })

  it('文件超过 10MB：先挡下来，别等整个传上去再退回', async () => {
    await open()
    await pick(makeFile('大表.xlsx', 11 * 1024 * 1024))
    expect(msgErr).toHaveBeenCalledWith('文件太大，单次最多 10MB，请拆分后再导')
    expect(wrapper.find('.file-name').exists()).toBe(false)
  })

  it('选对文件：显示文件名、按钮变可用、「选择文件」改叫「重新选择」', async () => {
    await open()
    await pick(makeFile('往来.xlsx'))
    expect(wrapper.find('.file-name').text()).toBe('往来.xlsx')
    expect(importBtn().attributes('disabled')).toBeUndefined()
    expect(wrapper.text()).toContain('重新选择')
  })
})

describe('RecordImportDialog 整批校验不过', () => {
  it('一条都不写：说清「本次没有写入任何数据」，逐行列出要改的行，并标明重复行数', async () => {
    importRecords.mockResolvedValueOnce(aborted)
    await open()
    await pick(makeFile('往来.xlsx'))
    await importBtn().trigger('click')
    await flushPromises()

    const tip = wrapper.find('.abort-tip').text().replace(/\s+/g, '')
    expect(tip).toContain('校验没通过')
    expect(tip).toContain('2行需要先改')
    expect(tip).toContain('其中1行是重复的')
    expect(tip).toContain('本次没有写入任何数据')
    expect(wrapper.find('.fails-head').text()).toBe('需要先改好的行')
    expect(wrapper.findAll('.fail-row')).toHaveLength(2)
    expect(wrapper.findAll('.fail-row')[0].text()).toContain('第 2 行')
    expect(msgWarn).toHaveBeenCalledWith('校验没通过：2 行需要改，本次没有写入任何数据')
    // 一条没入账，就不该通知父级刷新列表
    expect(wrapper.emitted('imported')).toBeUndefined()
    // 结果出来后主按钮换成「完成」，不再重复导
    expect(wrapper.text()).toContain('完成')
  })
})

describe('RecordImportDialog 导入结果', () => {
  it('全部成功：统计行照实报，并通知父级刷新', async () => {
    importRecords.mockResolvedValueOnce({
      aborted: false,
      totalRows: 3,
      createdRecords: 3,
      createdContacts: 2,
      reusedContacts: 1,
      failedRows: 0,
      failures: []
    })
    await open()
    await pick(makeFile('往来.xlsx'))
    await importBtn().trigger('click')
    await flushPromises()

    const stats = wrapper.findAll('.stat .num').map((n) => n.text())
    expect(stats).toEqual(['3', '3', '2', '1', '0'])
    expect(msgOk).toHaveBeenCalledWith('导入完成，已入账 3 条')
    expect(wrapper.emitted('imported')).toBeTruthy()
    expect(wrapper.find('.fails').exists()).toBe(false)
  })

  it('部分失败：成功与失败分开报，失败行仍逐条列出', async () => {
    importRecords.mockResolvedValueOnce({
      aborted: false,
      totalRows: 3,
      createdRecords: 2,
      createdContacts: 1,
      reusedContacts: 1,
      failedRows: 1,
      failures: [{ rowNo: 3, message: '金额不是数字' }]
    })
    await open()
    await pick(makeFile('往来.xlsx'))
    await importBtn().trigger('click')
    await flushPromises()

    expect(msgWarn).toHaveBeenCalledWith('导入完成，成功 2 条，失败 1 条')
    expect(wrapper.find('.fails-head').text()).toBe('没导进去的行')
    expect(wrapper.find('.fail-row').text()).toContain('金额不是数字')
    expect(wrapper.emitted('imported')).toBeTruthy()
  })
})

describe('RecordImportDialog 关窗', () => {
  it('✕ 只关窗，不触发导入', async () => {
    await open()
    await wrapper.find('.dlg-x').trigger('click')
    expect(wrapper.emitted('update:modelValue')).toEqual([[false]])
    expect(importRecords).not.toHaveBeenCalled()
  })
})
