import { describe, expect, test } from 'vitest'
import { logKeyPlaceholder } from '../../src/utils/logSearch'

// 提示词只能写后端真正参与匹配的字段：业务日志靠编号认对象，登录日志里只有账号、姓名、IP
describe('日志搜索提示', () => {
  test('业务日志：编号、姓名、详情', () => {
    expect(logKeyPlaceholder('op', false)).toBe('搜编号、姓名或详情')
    expect(logKeyPlaceholder('op', true)).toBe('搜编号/姓名/详情')
  })

  test('登录日志：账号、姓名、IP', () => {
    expect(logKeyPlaceholder('auth', false)).toBe('搜账号、姓名或 IP')
    expect(logKeyPlaceholder('auth', true)).toBe('搜账号/姓名/IP')
  })

  test('业务标签不承诺账号，登录标签不承诺详情', () => {
    expect(logKeyPlaceholder('op', false)).not.toContain('账号')
    expect(logKeyPlaceholder('auth', false)).not.toContain('详情')
  })

  test('没给标签时按业务日志出', () => {
    expect(logKeyPlaceholder(undefined, false)).toBe('搜编号、姓名或详情')
  })
})
