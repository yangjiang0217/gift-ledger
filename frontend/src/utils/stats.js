/*
 * 统计页的算法：净额、收支占比、环形图分段、条形图上限、未填金额提示。
 * 这几个原来写在 Stats.vue 的 computed 里，口径改一次要开浏览器才能验，搬到 utils 配单测。
 */

const num = (v) => Number(v || 0)

/* 净额 = 收 − 送，正负号交给 format.netText 去写 */
export function flowNet(inSum, outSum) {
  return num(inSum) - num(outSum)
}

/* 流量 = 收 + 送，环形图与占比都按它算分母 */
export function flowTotal(inSum, outSum) {
  return num(inSum) + num(outSum)
}

/* 收占比四舍五入到整数，送占比取剩下的，两段加起来正好 100，不会出现 99 或 101 */
export function flowSplit(inSum, outSum) {
  const total = flowTotal(inSum, outSum)
  if (total <= 0) return { inPct: 0, outPct: 0 }
  const inPct = Math.round((num(inSum) / total) * 100)
  return { inPct, outPct: 100 - inPct }
}

/* 环形图：周长 2πr，按百分比切两段；offset 决定从哪里起笔 */
export function ringSegments(percent, offsetPercent = 0, r = 46) {
  const circ = 2 * Math.PI * r
  const len = (num(percent) / 100) * circ
  const offset = (num(offsetPercent) / 100) * circ
  return {
    strokeDasharray: `${len} ${circ - len}`,
    strokeDashoffset: `${-offset}`
  }
}

/* 横向条形图的分母：全 0 时也要给 1，否则条形算出来是 NaN 宽度 */
export function barMax(rows = []) {
  return Math.max(1, ...rows.map((r) => Math.max(num(r.totalIn), num(r.totalOut))))
}

/* 送实物不知道价钱时金额留空：合计里没把它们算成 0 元，这里得说清 */
export function unknownAmountNote(n) {
  const count = num(n)
  return count > 0 ? `其中 ${count} 笔未填金额（实物）` : '全部往来条目'
}
