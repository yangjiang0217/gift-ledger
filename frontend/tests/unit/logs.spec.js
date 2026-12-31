import { describe, it, expect } from 'vitest'
import {
  ACTION_LABELS,
  AUTH_CODES,
  actionOptions,
  actionLabel,
  actionTone,
  hasLogFilter,
  parseLogTime,
  logDateText,
  logTimeText,
  logTabMeta,
  logEmptyText
} from '../../src/utils/logs'

/* 日志页的口径：标签、颜色、时间、空态文案 */

describe('动作标签与筛选选项', () => {
  it('业务标签列出增改作废等动作，但不给「删除往来」——往来现在只作废不删除', () => {
    const values = actionOptions('biz').map((a) => a.value)
    expect(values).toContain('RECORD_CREATE')
    expect(values).toContain('RECORD_VOID')
    expect(values).not.toContain('RECORD_DELETE')
  })

  it('业务标签里不混登录流水，登录标签里只有登录三类', () => {
    const biz = actionOptions('biz').map((a) => a.value)
    const auth = actionOptions('auth').map((a) => a.value)
    AUTH_CODES.forEach((c) => expect(biz).not.toContain(c))
    expect(auth.sort()).toEqual([...AUTH_CODES].sort())
    biz.filter((c) => c.startsWith('RECORD') || c.startsWith('USER')).forEach((c) =>
      expect(auth).not.toContain(c)
    )
  })

  it('旧日志里的删除动作仍能显示成文案（只是不在筛选里给）', () => {
    expect(actionLabel('RECORD_DELETE')).toBe('删除往来（旧）')
    expect(ACTION_LABELS.some((a) => a.value === 'RECORD_DELETE')).toBe(true)
  })

  it('未知动作码原样显示，空值给「操作」', () => {
    expect(actionLabel('SOMETHING_NEW')).toBe('SOMETHING_NEW')
    expect(actionLabel('')).toBe('操作')
    expect(actionLabel(null)).toBe('操作')
  })
})

describe('动作配色', () => {
  it('登录失败与锁定是坏色，登录成功是好色', () => {
    expect(actionTone('AUTH_LOGIN_FAIL')).toBe('tone-bad')
    expect(actionTone('AUTH_LOGIN_LOCK')).toBe('tone-bad')
    expect(actionTone('AUTH_LOGIN')).toBe('tone-ok')
  })

  it('按前缀分到记录、对象、账号三类，备份单独一色，其余归其它', () => {
    expect(actionTone('RECORD_IMPORT')).toBe('tone-record')
    expect(actionTone('CONTACT_DISABLE')).toBe('tone-contact')
    expect(actionTone('USER_RESET_PASSWORD')).toBe('tone-user')
    expect(actionTone('BACKUP_DOWNLOAD')).toBe('tone-backup')
    expect(actionTone('SYSTEM_NOTE')).toBe('tone-other')
    expect(actionTone('')).toBe('tone-other')
  })
})

describe('时间拆分', () => {
  it('T 分隔与空格分隔都认，拆成日期与时分秒', () => {
    expect(logDateText('2026-12-25T09:30:05')).toBe('2026-12-25')
    expect(logTimeText('2026-12-25 09:30:05')).toBe('09:30:05')
  })

  it('个位数的月日时分秒补零，不出现 2026-1-5 9:3:5', () => {
    expect(logDateText('2026-01-05T09:03:05')).toBe('2026-01-05')
    expect(logTimeText('2026-01-05T09:03:05')).toBe('09:03:05')
  })

  it('解析不出来时：日期回落原文，时间给空，不显示 NaN', () => {
    expect(parseLogTime('not-a-date')).toBeNull()
    expect(logDateText('not-a-date')).toBe('not-a-date')
    expect(logTimeText('not-a-date')).toBe('')
    expect(logDateText('')).toBe('')
    expect(logTimeText(null)).toBe('')
  })
})

describe('空态与标签页说明', () => {
  it('关键字只有空格不算筛过', () => {
    expect(hasLogFilter({ keyword: '   ' }, [])).toBe(false)
    expect(hasLogFilter({ keyword: '王' }, [])).toBe(true)
    expect(hasLogFilter({ action: 'RECORD_CREATE' }, [])).toBe(true)
    expect(hasLogFilter({}, ['2026-01-01', '2026-01-31'])).toBe(true)
  })

  it('筛过与没筛过的空态文案分开说', () => {
    expect(logEmptyText({ keyword: '王' }, [], 'biz')).toBe('没有符合条件的记录，换个条件试试')
    expect(logEmptyText({}, [], 'biz')).toContain('从现在起每一步都会留痕')
    expect(logEmptyText({}, [], 'auth')).toContain('还没有登录记录')
    expect(logEmptyText({ keyword: 'x' }, [], 'auth')).toContain('登录记录')
  })

  it('标签右侧说明：有条数才写条数，登录记录另外标「不进备份」', () => {
    expect(logTabMeta(12, 'biz')).toBe('共 12 条')
    expect(logTabMeta(12, 'auth')).toBe('共 12 条 · 不进备份')
    expect(logTabMeta(0, 'biz')).toBe('')
    expect(logTabMeta(0, 'auth')).toBe('不进备份')
  })
})
