import { test, expect } from '@playwright/test'
import { loginAs } from '../lib/app'

// 回归：借还余额是按对象实时轧出来的，不是存字段。
// 演示数据：张三 借出 2000 收回 500（净在我这 1500），李四 借入 1000 偿还 300（净欠他 700）。
// 期望：应收 ¥1500.00（1 人）、应付 ¥700.00（1 人）、净债权 ¥800.00，按对象卡片里张三排在李四前面。
test('借还：四类流水轧成应收/应付/净债权，按对象排序正确', async ({ page }) => {
  await loginAs(page)
  await page.goto('/#/debts')

  await expect(page.locator('.sum.in .v')).toHaveText('¥1500.00')
  await expect(page.locator('.sum.out .v')).toHaveText('¥700.00')
  await expect(page.locator('.sum.net .v')).toHaveText('¥800.00')

  await expect(page.locator('.sum.in em')).toHaveText('1 人')
  await expect(page.locator('.sum.out em')).toHaveText('1 人')
  await expect(page.locator('.sum.net em')).toContainText('别人欠我')

  const who = page.locator('.who-track .who-item b')
  await expect(who.first()).toBeVisible()
  await expect(who.first()).toHaveText('张三')
  await expect(who.nth(1)).toHaveText('李四')

  // 点张三这张卡，流水只剩他的
  await page.locator('.who-track .who-item', { hasText: '张三' }).first().click()
  const names = page.locator('.el-table__body .nm')
  await expect(names.first()).toBeVisible()
  await expect(names.filter({ hasNotText: '张三' })).toHaveCount(0)
})
