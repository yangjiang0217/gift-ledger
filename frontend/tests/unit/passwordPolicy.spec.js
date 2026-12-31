import { describe, expect, test } from 'vitest'
import { checkPassword, describeViolation, badPositions, passesPassword, CODE, MAX_BYTES, MAX_LENGTH, MIN_LENGTH } from '../../src/utils/passwordPolicy'

// 前端这份是后端 PasswordPolicy.java 的镜像：为了边输边提示才在前端再算一遍。
// 两边规则必须一致，这里的用例与后端 PasswordPolicyTest 对齐，改规则时两边一起改。
const codes = (pwd, username, realName) => checkPassword(pwd, username, realName).map((v) => v.code)

describe('口令策略', () => {
  test('合规口令通过', () => {
    expect(passesPassword('Kx7#mQ2$vL9w')).toBe(true)
    expect(checkPassword('Kx7#mQ2$vL9w')).toEqual([])
  })

  test('长度下限与上限', () => {
    expect(MIN_LENGTH).toBe(12)
    expect(MAX_LENGTH).toBe(64)
    expect(codes('Kx7#mQ2$vL9')).toContain(CODE.LENGTH)
    // 刚好 64 位是允许的上限，65 位以上才拒
    expect(codes('Kx7#mQ2$vL9w' + 'aB3!'.repeat(13))).not.toContain(CODE.LENGTH)
    expect(codes('Kx7#mQ2$vL9w' + 'aB3!'.repeat(14))).toContain(CODE.LENGTH)
  })

  test('空口令只报长度', () => {
    expect(checkPassword('')).toEqual([{ code: CODE.LENGTH, start: 0, end: 0 }])
  })

  test('超过 72 字节按字节报，汉字一个字算 3 字节', () => {
    expect(MAX_BYTES).toBe(72)
    // 12 个 ASCII 加 21 个汉字 = 12 + 63 = 75 字节，BCrypt 会把超出的丢掉
    expect(codes('Kx7#mQ2$vL9w' + '中'.repeat(21))).toContain(CODE.BYTE_LENGTH)
  })

  test('中文、空格、全角、表情都拒，并给出位置', () => {
    expect(codes('Kx7#mQ2$vL9中')).toContain(CODE.ILLEGAL_CHAR)
    expect(codes('Kx7# mQ2$vL9w')).toContain(CODE.ILLEGAL_CHAR)
    expect(codes('Kx7#mQ2$vL9ｗ')).toContain(CODE.ILLEGAL_CHAR)
    expect(codes('Kx7#mQ2$vL9w😀')).toContain(CODE.ILLEGAL_CHAR)
  })

  test('四类字符至少三类', () => {
    // 只有小写字母 + 数字、只有大写字母 + 数字，都是两类，要拒
    expect(codes('kx7mq2vl9wbq')).toContain(CODE.CATEGORY)
    expect(codes('KX7MQ2VL9WBQ')).toContain(CODE.CATEGORY)
    // 字母 + 数字 + 符号已是三类，放行
    expect(passesPassword('kx7mq2vl9w##')).toBe(true)
    expect(passesPassword('Kx7#mQ2$vL9w')).toBe(true)
  })

  test('键盘横竖斜连排', () => {
    expect(codes('qwertyKx7#mQ')).toContain(CODE.KEYBOARD_PATH)
    expect(codes('Kx7#mQzaq1')).toContain(CODE.KEYBOARD_PATH)
  })

  test('数字连排含步长 2', () => {
    expect(codes('Kx7#mQ123zL9')).toContain(CODE.SEQ_DIGIT)
    expect(codes('Kx7#mQ1357zL')).toContain(CODE.SEQ_DIGIT)
  })

  test('字母连排正反都算', () => {
    expect(codes('Kx7#mQabczL9')).toContain(CODE.SEQ_LETTER)
    expect(codes('Kx7#mQzyx2L9w')).toContain(CODE.SEQ_LETTER)
  })

  test('同字符三连', () => {
    expect(codes('Kx7#mQaaa9w!')).toContain(CODE.SAME_CHAR_RUN)
  })

  test('整串重复小段', () => {
    expect(codes('Kx7#Kx7#Kx7#Kx7#')).toContain(CODE.BLOCK_REPEAT)
  })

  test('常见弱口令', () => {
    expect(codes('password1')).toContain(CODE.WEAK_DICTIONARY)
    expect(codes('Admin123456')).toContain(CODE.WEAK_DICTIONARY)
    expect(codes('qwertyuiop12')).toContain(CODE.WEAK_DICTIONARY)
  })

  test('整串是日期或手机号', () => {
    expect(codes('20260810')).toContain(CODE.DATE_LIKE)
    expect(codes('13800138000')).toContain(CODE.PHONE_LIKE)
    // 2026 年 13 月不是有效日期，不能误判
    expect(codes('20261310')).not.toContain(CODE.DATE_LIKE)
  })

  test('不能和账号名或姓名一样', () => {
    expect(codes('Kx7#mQ2$vL9w', 'Kx7#mQ2$vL9w')).toContain(CODE.ACCOUNT_LIKE)
    expect(codes('Kx7#mQ2$vL9w', null, 'Kx7#mQ2$vL9w')).toContain(CODE.ACCOUNT_LIKE)
  })

  test('文案只说规则与位置，不复述密码内容', () => {
    const [v] = checkPassword('Kx7#mQ123zL9')
    const text = describeViolation(v)
    expect(text).toContain('第')
    expect(text).not.toContain('123')
  })

  test('只有「某一段」的问题才标位；整串问题不标红', () => {
    const local = badPositions(checkPassword('Kx7#mQ123zL9'))
    expect(local.size).toBeGreaterThan(0)

    const whole = badPositions([{ code: CODE.WEAK_DICTIONARY, start: 1, end: 12 }])
    expect(whole.size).toBe(0)
  })

  test('位置是 1 起，且区间落在口令长度内', () => {
    checkPassword('Kx7#mQ123zL9').forEach((v) => {
      expect(v.start).toBeGreaterThanOrEqual(1)
      expect(v.end).toBeLessThanOrEqual('Kx7#mQ123zL9'.length)
    })
  })
})
