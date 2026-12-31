// 回归：记录只作废、不物理删除。作废后默认列表里看不到，打开「显示已作废」能看到「已作废」标记，还能恢复。
// 原来的错：作废后用户以为记录丢了；或者作废只改内存、刷新又回来了。
export const name = 'records-void-and-restore'
export const title = '往来记录：作废后默认看不到、开「显示已作废」能看到并可恢复'
export const viewport = 'desktop'

const totalNum = (page) =>
  page.ev(`(() => { const n = document.querySelector('.page-sub .num'); return n ? Number(n.textContent.trim()) : null })()`)

const voidBadges = (page) => page.ev(`document.querySelectorAll('.void-badge').length`)

const clickText = (page, text) =>
  page.ev(`(() => {
    const b = [...document.querySelectorAll('.el-table__body .el-button')].find((x) => x.textContent.trim() === '${text}')
    if (!b) return false
    b.click()
    return true
  })()`)

const confirmBox = (page) =>
  page.ev(`(() => {
    const b = document.querySelector('.el-message-box__btns .el-button--primary')
    if (!b) return false
    b.click()
    return true
  })()`)

export default async function run({ page, baseUrl, shots, sleep }) {
  await page.goto(`${baseUrl}/#/records`)
  await sleep(1200)

  const before = await totalNum(page)
  if (!before) throw new Error('列表没加载出「共 N 笔」')

  if (!(await clickText(page, '作废'))) throw new Error('第一行没有「作废」按钮')
  await sleep(600)
  if (!(await confirmBox(page))) throw new Error('作废没有二次确认弹窗')
  await sleep(1400)

  const afterVoid = await totalNum(page)
  if (afterVoid !== before - 1) throw new Error(`作废后条数不对：作废前 ${before}，作废后 ${afterVoid}`)
  if ((await voidBadges(page)) !== 0) throw new Error('作废的记录还留在默认列表里')

  // 打开「显示已作废」，被作废的那一条要能看见并带标记
  await page.ev(`document.querySelector('.show-void .el-switch').click()`)
  await sleep(1400)
  const withVoided = await totalNum(page)
  if (withVoided !== before) throw new Error(`勾选「显示已作废」后条数没回来：${withVoided}，应为 ${before}`)
  if ((await voidBadges(page)) < 1) throw new Error('勾选「显示已作废」后看不到「已作废」标记')

  await page.shot(`${shots}/records-voided.png`)

  // 恢复这一条，标记消失
  if (!(await clickText(page, '恢复'))) throw new Error('作废的这条没有「恢复」按钮')
  await sleep(600)
  if (!(await confirmBox(page))) throw new Error('恢复没有二次确认弹窗')
  await sleep(1400)
  if ((await voidBadges(page)) !== 0) throw new Error('恢复后仍有「已作废」标记')

  // 关掉「显示已作废」，回到默认视角，别把状态留给后面的用例
  await page.ev(`document.querySelector('.show-void .el-switch').click()`)
  await sleep(800)
  const final = await totalNum(page)
  if (final !== before) throw new Error(`恢复并关闭开关后条数应回到 ${before}，实际 ${final}`)
}
