// 回归：借还余额是按对象实时轧出来的，不是存字段。
// 演示数据：张三 借出 2000 收回 500（净在我这 1500），李四 借入 1000 偿还 300（净欠他 700）。
// 期望：应收 ¥1500.00（1 人）、应付 ¥700.00（1 人）、净债权 ¥800.00，按对象卡片里张三排在李四前面。
export const name = 'debts-summary-balance'
export const title = '借还：四类流水轧成应收/应付/净债权，按对象排序正确'
export const viewport = 'desktop'

const text = (page, sel) =>
  page.ev(`(() => { const e = document.querySelector('${sel}'); return e ? e.textContent.replace(/\\s+/g, ' ').trim() : null })()`)

export default async function run({ page, baseUrl, shots, sleep }) {
  await page.goto(`${baseUrl}/#/debts`)
  await sleep(1400)

  const receivable = await text(page, '.sum.in .v')
  const payable = await text(page, '.sum.out .v')
  const net = await text(page, '.sum.net .v')

  if (receivable !== '¥1500.00') throw new Error(`应收合计不对：${receivable}`)
  if (payable !== '¥700.00') throw new Error(`应付合计不对：${payable}`)
  if (net !== '¥800.00') throw new Error(`净债权不对：${net}`)

  if ((await text(page, '.sum.in em')) !== '1 人') throw new Error(`欠我钱的人数不对：${await text(page, '.sum.in em')}`)
  if ((await text(page, '.sum.out em')) !== '1 人') throw new Error(`我欠钱的人数不对：${await text(page, '.sum.out em')}`)
  if (!(await text(page, '.sum.net em')).includes('别人欠我')) {
    throw new Error('净债权为正时应提示「整体是别人欠我」')
  }

  const whoOrder = await page.ev(`[...document.querySelectorAll('.who-track .who-item b')].map((b) => b.textContent.trim())`)
  if (!whoOrder.length) throw new Error('按对象看余额的卡片没渲染')
  if (whoOrder[0] !== '张三' || whoOrder[1] !== '李四') {
    throw new Error(`对象余额排序不对，应为 张三、李四，实际 ${whoOrder.join('、')}`)
  }

  await page.shot(`${shots}/debts-summary.png`)

  // 点张三这张卡，流水只剩他的
  await page.ev(`[...document.querySelectorAll('.who-track .who-item')].find((b) => b.textContent.includes('张三')).click()`)
  await sleep(1200)
  const names = await page.ev(`[...document.querySelectorAll('.el-table__body .nm')].map((e) => e.textContent.trim())`)
  if (!names.length) throw new Error('点对象卡片后流水为空')
  const others = names.filter((n) => n !== '张三')
  if (others.length) throw new Error(`点张三后混进了别人的流水：${others.join('、')}`)
}
