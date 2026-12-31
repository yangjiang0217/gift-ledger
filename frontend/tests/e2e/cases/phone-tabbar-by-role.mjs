// 回归：手机底栏中间那个凸起的「记一笔」按角色变化。
// 期望：管理员底栏有四个 Tab 加中间记账按钮；只读账号底栏仍是四个 Tab，但没有中间按钮。
export const name = 'phone-tabbar-by-role'
export const title = '手机底栏：中间「记一笔」管理员有、只读账号没有'
export const viewport = 'phone'

import { waitFor } from '../lib/harness.mjs'

const labels = (page) => page.ev(`[...document.querySelectorAll('.tabbar .tab .tlabel')].map((e) => e.textContent.trim())`)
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
  if (!(await waitFor(page, `!!document.querySelector('.app')`))) {
    throw new Error(`用 ${account} 登录后没进到手机外壳`)
  }
  await sleep(900)
}

export default async function run({ page, baseUrl, shots, sleep }) {
  await page.goto(`${baseUrl}/#/records`)
  await sleep(1400)

  const adminLabels = await labels(page)
  if (adminLabels.join('/') !== '概览/记录/对象/我的') {
    throw new Error(`管理员底栏 Tab 不对：${adminLabels.join('、')}`)
  }
  if (!(await has(page, '.tab-add'))) throw new Error('管理员手机底栏没有中间的「记一笔」按钮')

  await page.shot(`${shots}/phone-tabbar-admin.png`)

  await loginAs(page, baseUrl, 'zhidu', sleep)
  await page.goto(`${baseUrl}/#/records`)
  await sleep(1400)

  const viewerLabels = await labels(page)
  if (viewerLabels.join('/') !== '概览/记录/对象/我的') {
    throw new Error(`只读账号底栏 Tab 不对：${viewerLabels.join('、')}`)
  }
  if (await has(page, '.tab-add')) throw new Error('只读账号底栏仍能看到中间「记一笔」按钮')
  if (!(await has(page, '.tabbar.no-add'))) throw new Error('只读账号底栏没切到无按钮布局（少了 no-add）')

  await page.shot(`${shots}/phone-tabbar-viewer.png`)
}
