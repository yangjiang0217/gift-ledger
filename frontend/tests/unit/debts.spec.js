import { describe, it, expect } from 'vitest'
import {
  DEBT_TYPES,
  debtLabel,
  debtEmptyText,
  voidRowClass,
  debtTogglePrompt,
  recordTogglePrompt
} from '../../src/utils/debts'
import { money } from '../../src/utils/format'

/* 借还页口径：四类借还、空态文案、作废行样式、作废/恢复的确认文案 */

describe('借还四类', () => {
  it('四类按「他欠我 / 我欠他」分两侧', () => {
    expect(DEBT_TYPES.map((t) => t.value)).toEqual(['lend', 'collect', 'borrow', 'repay'])
    expect(DEBT_TYPES.filter((t) => t.tone === 'in').map((t) => t.label)).toEqual(['借出', '收回'])
    expect(DEBT_TYPES.filter((t) => t.tone === 'out').map((t) => t.label)).toEqual(['借入', '偿还'])
  })

  it('未知类型回落成「借还」，不显示空', () => {
    expect(debtLabel('lend')).toBe('借出')
    expect(debtLabel('')).toBe('借还')
    expect(debtLabel('weird')).toBe('借还')
  })
})

describe('空态文案', () => {
  it('筛过就说换个筛选，没筛过就说还没记过', () => {
    expect(debtEmptyText({ keyword: '王' })).toContain('换个筛选')
    expect(debtEmptyText({ debtSubType: 'lend' })).toContain('换个筛选')
    expect(debtEmptyText({ contactId: 3 })).toContain('换个筛选')
    expect(debtEmptyText({ keyword: '   ' })).toContain('还没有借还记录')
    expect(debtEmptyText({})).toContain('还没有借还记录')
  })
})

describe('作废行样式', () => {
  it('只有 status=0 的行弱化', () => {
    expect(voidRowClass({ status: 0 })).toBe('row-voided')
    expect(voidRowClass({ status: 1 })).toBe('')
    expect(voidRowClass(null)).toBe('')
  })
})

describe('借还的作废/恢复确认', () => {
  const row = {
    id: 9,
    status: 1,
    contactName: '王五',
    contactAddress: '幸福小区',
    recordDate: '2026-01-05',
    debtSubType: 'lend',
    amount: 500
  }

  it('文案里点明对象、日期、类型与金额，金额走同一套 money 写法', () => {
    const p = debtTogglePrompt(row, 0, money)
    expect(p.title).toBe('作废借还')
    expect(p.message).toContain('王五（幸福小区） · 2026-01-05 · 借出 ¥500.00')
    expect(p.message).toContain('不再算进余额')
    expect(p.options.confirmButtonClass).toBe('el-button--danger')
  })

  it('恢复文案不一样，确认键不是危险色', () => {
    const p = debtTogglePrompt(row, 1, money)
    expect(p.title).toBe('恢复借还')
    expect(p.message.startsWith('确定恢复')).toBe(true)
    expect(p.options.confirmButtonClass).toBe('')
  })

  it('没填地址时只写名字', () => {
    const p = debtTogglePrompt({ ...row, contactAddress: '' }, 0, money)
    expect(p.message).toContain('王五 · 2026-01-05')
    expect(p.message).not.toContain('（')
  })

  it('连名字都没有时说「未指定对象」，不留空白', () => {
    const p = debtTogglePrompt({ ...row, contactName: '' }, 0, money)
    expect(p.message).toContain('未指定对象')
  })
})

describe('记录的作废/恢复确认', () => {
  const row = {
    id: 15,
    status: 1,
    contactName: '李四',
    contactAddress: '',
    recordDate: '2026-02-01',
    reason: '结婚',
    amount: 800
  }

  it('记录说的是事由，不说借还类型与金额；强调不计入统计与导出', () => {
    const p = recordTogglePrompt(row, 0)
    expect(p.title).toBe('作废记录')
    expect(p.message).toContain('李四 · 2026-02-01 · 结婚')
    expect(p.message).toContain('不计入统计')
    expect(p.message).not.toContain('借出')
    expect(p.message).not.toContain('¥')
  })

  it('没填事由时写「未填事由」，别留个空白点', () => {
    const p = recordTogglePrompt({ ...row, reason: '' }, 1)
    expect(p.message).toContain('未填事由')
    expect(p.title).toBe('恢复记录')
  })
})
