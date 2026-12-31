import { describe, expect, test } from 'vitest'
import { isRecordDirty, recordSnapshot } from '../../src/utils/recordForm'

// 编辑弹窗「没改就不许保存」的判定：界面置灰、点了不发请求，后端也判等早退，两边规则一致
function form(extra = {}) {
  return {
    id: 15,
    contactId: 1,
    recordDate: '2026-08-10',
    recordKind: 'gift',
    debtSubType: '',
    direction: '收到',
    reason: '结婚',
    giftCategory: '现金',
    amount: 2000,
    giftContent: '',
    remark: '',
    version: 3,
    ...extra
  }
}

describe('编辑弹窗的改动判定', () => {
  test('快照只留参与比较的字段，空值统一成空串', () => {
    const snap = recordSnapshot(form({ amount: null, remark: '  ', giftContent: undefined }))
    expect(snap).toEqual({
      contactId: '1',
      recordDate: '2026-08-10',
      debtSubType: '',
      direction: '收到',
      reason: '结婚',
      giftCategory: '现金',
      amount: '',
      giftContent: '',
      remark: ''
    })
  })

  test('新建一律算改动，不受快照影响', () => {
    expect(isRecordDirty(form({ id: null }), null)).toBe(true)
    expect(isRecordDirty(form({ id: null }), recordSnapshot(form()))).toBe(true)
  })

  test('编辑时一个字都没改不算改动', () => {
    const origin = recordSnapshot(form())
    expect(isRecordDirty(form(), origin)).toBe(false)
  })

  test('首尾空白与空值写法不同，但不算改动', () => {
    const origin = recordSnapshot(form({ remark: '', giftContent: null }))
    const now = form({ remark: '   ', giftContent: '' })
    expect(isRecordDirty(now, origin)).toBe(false)
  })

  test('金额按数值比：700 与 700.00 是同一次金额', () => {
    const origin = recordSnapshot(form({ amount: 700 }))
    expect(isRecordDirty(form({ amount: '700.00' }), origin)).toBe(false)
    expect(isRecordDirty(form({ amount: 700.01 }), origin)).toBe(true)
  })

  test('对象 id 是数字还是字符串都算同一个对象', () => {
    const origin = recordSnapshot(form({ contactId: 1 }))
    expect(isRecordDirty(form({ contactId: '1' }), origin)).toBe(false)
    expect(isRecordDirty(form({ contactId: 2 }), origin)).toBe(true)
  })

  test('改金额、日期、方向、类型都算改动', () => {
    const origin = recordSnapshot(form())
    expect(isRecordDirty(form({ amount: 2001 }), origin)).toBe(true)
    expect(isRecordDirty(form({ recordDate: '2026-08-11' }), origin)).toBe(true)
    expect(isRecordDirty(form({ direction: '送出' }), origin)).toBe(true)
    expect(isRecordDirty(form({ giftCategory: '实物' }), origin)).toBe(true)
    expect(isRecordDirty(form({ reason: '满月' }), origin)).toBe(true)
  })

  test('快照之外的字段（版本号、记录类型）变了不算改动', () => {
    const origin = recordSnapshot(form())
    expect(isRecordDirty(form({ version: 4 }), origin)).toBe(false)
    expect(isRecordDirty(form({ recordKind: 'debt' }), origin)).toBe(false)
  })

  test('还没留快照时按有改动处理，不挡住真改动', () => {
    expect(isRecordDirty(form(), null)).toBe(true)
    expect(isRecordDirty(null, recordSnapshot(form()))).toBe(true)
  })
})
