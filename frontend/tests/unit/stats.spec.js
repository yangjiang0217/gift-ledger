import { describe, it, expect } from 'vitest'
import {
  flowNet,
  flowTotal,
  flowSplit,
  ringSegments,
  barMax,
  unknownAmountNote
} from '../../src/utils/stats'

/* 统计页口径：净额、占比、环形图与条形图的分母、未填金额提示 */

describe('净额与流量', () => {
  it('净额是收减送，空值与字符串都按数字算', () => {
    expect(flowNet(3000, 3310)).toBe(-310)
    expect(flowNet('1200', '200')).toBe(1000)
    expect(flowNet(null, undefined)).toBe(0)
    expect(flowNet(500, null)).toBe(500)
  })

  it('流量是收加送', () => {
    expect(flowTotal(3000, 3310)).toBe(6310)
    expect(flowTotal(null, null)).toBe(0)
  })
})

describe('收支占比', () => {
  it('两段加起来正好 100，不会出现 99 或 101', () => {
    const { inPct, outPct } = flowSplit(1, 2)
    expect(inPct).toBe(33)
    expect(outPct).toBe(67)
    expect(inPct + outPct).toBe(100)
  })

  it('全是收入时送占比 0；没有流量时两段都是 0（不是 100/0）', () => {
    expect(flowSplit(500, 0)).toEqual({ inPct: 100, outPct: 0 })
    expect(flowSplit(0, 500)).toEqual({ inPct: 0, outPct: 100 })
    expect(flowSplit(0, 0)).toEqual({ inPct: 0, outPct: 0 })
  })

  it('字符串金额也照算，别因为类型不同出 NaN', () => {
    expect(flowSplit('250', '250')).toEqual({ inPct: 50, outPct: 50 })
  })
})

describe('环形图分段', () => {
  it('50% 时弧长正好是周长的一半，另一半是空档', () => {
    const style = ringSegments(50, 0, 46)
    const circ = 2 * Math.PI * 46
    const [len, gap] = style.strokeDasharray.split(' ').map(Number)
    expect(len).toBeCloseTo(circ / 2, 6)
    expect(len + gap).toBeCloseTo(circ, 6)
    expect(style.strokeDashoffset).toBe('0')
  })

  it('第二段从第一段末尾起笔：offset 为负的对应弧长', () => {
    const style = ringSegments(30, 30, 46)
    const circ = 2 * Math.PI * 46
    expect(Number(style.strokeDashoffset)).toBeCloseTo(-circ * 0.3, 6)
  })

  it('0% 时弧长为 0，整个圆都是空档', () => {
    const style = ringSegments(0, 0, 46)
    const [len] = style.strokeDasharray.split(' ').map(Number)
    expect(len).toBe(0)
  })
})

describe('条形图分母与未填金额提示', () => {
  it('取收/送里较大的那个当分母', () => {
    expect(barMax([{ totalIn: 100, totalOut: 80 }, { totalIn: 30, totalOut: 260 }])).toBe(260)
  })

  it('全为 0 或空数组时给 1，避免条形算成 NaN 宽度', () => {
    expect(barMax([])).toBe(1)
    expect(barMax([{ totalIn: 0, totalOut: 0 }])).toBe(1)
    expect(barMax([{}, { totalIn: null }])).toBe(1)
  })

  it('有未填金额的笔就说清有几笔，没有就说「全部往来条目」', () => {
    expect(unknownAmountNote(2)).toBe('其中 2 笔未填金额（实物）')
    expect(unknownAmountNote(0)).toBe('全部往来条目')
    expect(unknownAmountNote(null)).toBe('全部往来条目')
  })
})
