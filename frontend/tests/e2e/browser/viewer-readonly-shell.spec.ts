import { test, expect } from '@playwright/test'
import { loginAs } from '../lib/app'

// 回归：只读账号（viewer）只能看，界面上不该出现任何写入口。
// 期望：管理员能看到「用户管理 / 操作日志」与「＋ 记一笔」「一键备份下载」；
//      只读账号这些全部消失，往来记录页也没有「编辑 / 作废 / 导入」，但导出还在。
test('只读账号：用户管理、日志、记账、备份、编辑作废入口全部不出现', async ({ page }) => {
  await loginAs(page)
  await page.goto('/#/records')

  const nav = page.locator('.nav-item')
  await expect(nav.first()).toBeVisible()
  const adminNav = await nav.allInnerTexts()
  expect(adminNav).toContain('用户管理')
  expect(adminNav).toContain('操作日志')
  await expect(page.locator('.quick-add')).toBeVisible()
  await expect(page.locator('.backup-btn')).toBeVisible()

  await loginAs(page, 'zhidu')
  await page.goto('/#/records')

  await expect(nav.first()).toBeVisible()
  await expect.poll(async () => (await nav.allInnerTexts()).join('|')).not.toContain('用户管理')
  const viewerNav = await nav.allInnerTexts()
  expect(viewerNav).not.toContain('操作日志')
  expect(viewerNav).toContain('往来记录')
  await expect(page.locator('.quick-add')).toHaveCount(0)
  await expect(page.locator('.backup-btn')).toHaveCount(0)

  // 行内不该有任何按钮
  await expect(page.locator('.el-table__body .el-button')).toHaveCount(0)

  const headOps = page.locator('.head-ops .el-button')
  await expect(headOps.first()).toBeVisible()
  await expect(headOps.filter({ hasText: '导入' })).toHaveCount(0)
  expect((await headOps.allInnerTexts()).join('|')).toContain('导出')
})
