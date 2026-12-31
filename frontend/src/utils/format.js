/**
 * 金额与比值的显示口径。
 * 原来每个页面各写一份 toFixed(2)、各拼各的正负号，改一处漏一处；
 * 收在这里之后页面只调用，页面之间不会一个写 −、一个写 -。
 */

/** 两位小数的金额（不带 ¥），空值当 0 */
export function money(v) {
  return Number(v || 0).toFixed(2)
}

/** 列表里的金额：没填金额写破折号，填了带 ¥ */
export function amountText(v) {
  return v == null ? '—' : '¥' + Number(v).toFixed(2)
}

/**
 * 带符号的净额：负数写成 −¥310.00 而不是 ¥−310.00，正好零写 ¥0.00。
 * 减号用「−」（U+2212），与统计页、借还页保持同一种写法。
 */
export function netText(v) {
  const n = Number(v || 0)
  if (n === 0) return '¥0.00'
  return (n > 0 ? '' : '−') + '¥' + Math.abs(n).toFixed(2)
}

/** 借还四类：借出、借入是钱出去，收回、偿还反过来，符号写在金额前面 */
export function signOf(sub) {
  return sub === 'lend' || sub === 'borrow' ? '+' : '−'
}

/** 图表轴上的短数字：一千以上折成 k，免得轴上挤满五位数 */
export function shortMoney(v) {
  const n = Number(v || 0)
  return n >= 1000 ? `${(n / 1000).toFixed(1)}k` : n.toFixed(0)
}

/** 条形占比：非零最少给 8%，不然小额的条看起来像没有 */
export function percent(v, max) {
  const n = Number(v || 0)
  if (!n) return '0%'
  return `${Math.max(8, Math.round((n / max) * 100))}%`
}
