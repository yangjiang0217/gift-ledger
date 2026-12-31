import { describe, it, expect } from 'vitest'
import {
  contactLabel,
  contactSnapshot,
  isContactDirty,
  statsMapById,
  contactTogglePrompt
} from '../../src/utils/contacts'

/* 往来对象口径：下拉标签、改动判定、按 id 取统计、停用确认文案 */

describe('下拉框标签', () => {
  it('有地址就把地址带上，重名的两位才分得清', () => {
    expect(contactLabel({ name: '王五', address: '幸福小区 3-2-501' })).toBe('王五 · 幸福小区 3-2-501')
    expect(contactLabel({ name: '王五', address: '' })).toBe('王五')
  })

  it('记录里带出来的是 contactName/contactAddress，同一套写法', () => {
    expect(contactLabel({ contactName: '李四', contactAddress: '东街 8 号' })).toBe('李四 · 东街 8 号')
    expect(contactLabel({ contactName: '李四' })).toBe('李四')
  })

  it('空对象给空串，不给人显示 undefined', () => {
    expect(contactLabel(null)).toBe('')
    expect(contactLabel({})).toBe('')
  })
})

describe('编辑「改没改」', () => {
  const origin = contactSnapshot({ name: '王五', address: '幸福小区', remark: '舅' })

  it('新建一律算改动', () => {
    expect(isContactDirty({ id: null, name: '' }, null)).toBe(true)
  })

  it('没动过不算改动；只加首尾空格也不算', () => {
    expect(isContactDirty({ id: 3, name: '王五', address: '幸福小区', remark: '舅' }, origin)).toBe(false)
    expect(isContactDirty({ id: 3, name: '  王五 ', address: '幸福小区  ', remark: '舅' }, origin)).toBe(false)
  })

  it('三样里改任何一样都算改动', () => {
    expect(isContactDirty({ id: 3, name: '王五五', address: '幸福小区', remark: '舅' }, origin)).toBe(true)
    expect(isContactDirty({ id: 3, name: '王五', address: '新地址', remark: '舅' }, origin)).toBe(true)
    expect(isContactDirty({ id: 3, name: '王五', address: '幸福小区', remark: '舅舅' }, origin)).toBe(true)
  })

  it('快照把空值统一成空串，null 与 undefined 不会互相算改动', () => {
    const o = contactSnapshot({ name: null, address: undefined, remark: 'x' })
    expect(o).toEqual({ name: '', address: '', remark: 'x' })
    expect(isContactDirty({ id: 1, name: '', address: '', remark: 'x' }, o)).toBe(false)
  })
})

describe('按对象取统计', () => {
  it('按 contactId 建索引，空行与缺 id 的行跳过', () => {
    const map = statsMapById([
      { contactId: 3, count: 5 },
      { contactId: 4, count: 1 },
      null,
      { count: 9 }
    ])
    expect(Object.keys(map)).toEqual(['3', '4'])
    expect(map[3].count).toBe(5)
  })

  it('接口失败给空数组时不炸，返回空映射', () => {
    expect(statsMapById([])).toEqual({})
    expect(statsMapById(undefined)).toEqual({})
  })
})

describe('停用/恢复的确认文案', () => {
  it('停用时说明「记账选不到、历史仍显示、可恢复」，确认键是危险色', () => {
    const p = contactTogglePrompt({ name: '王五' }, 0)
    expect(p.title).toBe('停用对象')
    expect(p.message).toContain('停用「王五」')
    expect(p.message).toContain('已有的往来记录仍会正常显示')
    expect(p.options.confirmButtonText).toBe('确定停用')
    expect(p.options.confirmButtonClass).toBe('el-button--danger')
  })

  it('恢复启用文案不一样，确认键保持默认色', () => {
    const p = contactTogglePrompt({ name: '王五' }, 1)
    expect(p.title).toBe('恢复启用')
    expect(p.message).toContain('可以重新选到它')
    expect(p.options.confirmButtonText).toBe('确定启用')
    expect(p.options.confirmButtonClass).toBe('')
  })
})
