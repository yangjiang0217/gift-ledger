// 回归：只读账号（viewer）只能看，界面上不该出现任何写入口。
// 期望：管理员能看到「用户管理 / 操作日志」与「＋ 记一笔」「一键备份下载」；
//      只读账号这些全部消失，往来记录页也没有「编辑 / 作废 / 导入」。
export const name = 'viewer-readonly-shell'
export const title = '只读账号：用户管理、日志、记账、备份、编辑作废入口全部不出现'
export const viewport = 'desktop'

import { waitFor } from '../lib/harness.mjs'

const navLabels = (page) => page.ev(`[...document.querySelectorAll('.nav-item')].map((e) => e.textContent.trim())`)
const has = (page, sel) => page.ev(`!!document.querySelector('${sel}')`)

async function loginAs(page, baseUrl, account, sleep) {
  await page.ev(`localStorage.removeItem('token'); localStorage.removeItem('user')`)
  await page.goto(`${baseUrl}/#/login`)
  await sleep(1000)
  const clicked = await page.ev(`(() => {
    const rows = [...document.querySelectorAll('.demo-row')]
    const row = rows.find((r) => r.textContent.includes('${account}'))
    if (!row) return false
    row.click()
    return true
  })()`)
  if (!clicked) throw new Error(`登录页找不到演示账号 ${account}`)
  await sleep(400)
  await page.ev(`document.querySelector('.login-btn').click()`)
  if (!(await waitFor(page, `!!document.querySelector('.shell, .app')`))) {
    throw new Error(`用 ${account} 登录后没进到账本外壳`)
  }
  await sleep(900)
}

export default async function run({ page, baseUrl, shots, sleep }) {
  // 用例开头 harness 已用管理员身份登录
  await page.goto(`${baseUrl}/#/records`)
  await sleep(1200)

  const adminNav = await navLabels(page)
  if (!adminNav.includes('用户管理') || !adminNav.includes('操作日志')) {
    throw new Error(`管理员左侧菜单缺项：${adminNav.join('、')}`)
  }
  if (!(await has(page, '.quick-add'))) throw new Error('管理员看不到「＋ 记一笔」')
  if (!(await has(page, '.backup-btn'))) throw new Error('管理员看不到「一键备份下载」')

  await loginAs(page, baseUrl, 'zhidu', sleep)
  await page.goto(`${baseUrl}/#/records`)
  await sleep(1400)

  const viewerNav = await navLabels(page)
  if (viewerNav.includes('用户管理') || viewerNav.includes('操作日志')) {
    throw new Error(`只读账号还能看到管理员菜单：${viewerNav.join('、')}`)
  }
  if (!viewerNav.includes('往来记录')) throw new Error(`只读账号的菜单不对：${viewerNav.join('、')}`)
  if (await has(page, '.quick-add')) throw new Error('只读账号仍能看到「＋ 记一笔」')
  if (await has(page, '.backup-btn')) throw new Error('只读账号仍能看到「一键备份下载」')

  const rowButtons = await page.ev(`[...document.querySelectorAll('.el-table__body .el-button')].map((b) => b.textContent.trim())`)
  if (rowButtons.length) throw new Error(`只读账号的行内还能点：${rowButtons.join('、')}`)

  const headOps = await page.ev(`[...document.querySelectorAll('.head-ops .el-button')].map((b) => b.textContent.trim())`)
  if (headOps.some((t) => t.includes('导入'))) throw new Error(`只读账号还能看到「导入」：${headOps.join('、')}`)
  if (!headOps.some((t) => t.includes('导出'))) throw new Error('只读账号应当还能导出')

  await page.shot(`${shots}/viewer-records.png`)
}
