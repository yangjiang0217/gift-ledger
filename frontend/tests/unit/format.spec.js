import { describe, expect, test } from 'vitest'
import { amountText, money, netText, percent, shortMoney, signOf } from '../../src/utils/format'

// 金额口径统一在这里：页面之间不能一个写 −、一个写 -，也不能一个 ¥1500 一个 ¥1500.00
describe('金额显示', () => {
  test('两位小数，空值当零', () => {
    expect(money(1500)).toBe('1500.00')
    expect(money('700.5')).toBe('700.50')
    expect(money(null)).toBe('0.00')
    expect(money(undefined)).toBe('0.00')
    expect(money('')).toBe('0.00')
    expect(money(0)).toBe('0.00')
  })

  test('列表金额带 ¥，没填金额写破折号', () => {
    expect(amountText(200)).toBe('¥200.00')
    expect(amountText('1800')).toBe('¥1800.00')
    expect(amountText(null)).toBe('—')
    expect(amountText(undefined)).toBe('—')
    // 0 是填了金额，不是没填
    expect(amountText(0)).toBe('¥0.00')
  })

  test('净额负号写在 ¥ 前面，用同一个减号', () => {
    expect(netText(800)).toBe('¥800.00')
    expect(netText(-310)).toBe('−¥310.00')
    expect(netText(0)).toBe('¥0.00')
    expect(netText(null)).toBe('¥0.00')
    // U+2212 减号，不是 ASCII 连字符
    expect(netText(-1).charCodeAt(0)).toBe(0x2212)
  })

  test('借还四类的正负号', () => {
    expect(signOf('lend')).toBe('+')
    expect(signOf('borrow')).toBe('+')
    expect(signOf('collect')).toBe('−')
    expect(signOf('repay')).toBe('−')
    expect(signOf(null)).toBe('−')
  })

  test('图表轴上的短数字', () => {
    expect(shortMoney(0)).toBe('0')
    expect(shortMoney(999)).toBe('999')
    expect(shortMoney(1000)).toBe('1.0k')
    expect(shortMoney(15000)).toBe('15.0k')
    expect(shortMoney(null)).toBe('0')
  })

  test('条形的占比，非零最少给 8%', () => {
    expect(percent(0, 100)).toBe('0%')
    expect(percent(1, 100000)).toBe('8%')
    expect(percent(50, 100)).toBe('50%')
    expect(percent(100, 100)).toBe('100%')
  })
})
