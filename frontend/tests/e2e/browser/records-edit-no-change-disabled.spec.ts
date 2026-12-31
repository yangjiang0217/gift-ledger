import { test, expect } from '@playwright/test'
import { loginAs } from '../lib/app'

// 回归：编辑一笔却什么都没改时，保存按钮必须置灰（后端同样判等早退，但界面不该让人白点）。
// 原来的错：保存按钮一直可点，点了弹「保存成功」，日志却什么也没留下。
// 期望：刚打开编辑弹窗时「保存」为 disabled；改了金额后立刻可点。
test('往来记录：编辑弹窗没有改动时「保存」置灰，改了就放开', async ({ page }) => {
  await loginAs(page)
  await page.goto('/#/records')

  await page.locator('.el-table__body .el-button', { hasText: '编辑' }).first().click()

  const save = page.locator('.dlg-foot .el-button', { hasText: '保存' }).first()
  await expect(save).toBeVisible()
  await expect(save).toBeDisabled()

  const amount = page.locator('.amount-wrap input').first()
  await amount.fill('888')
  await amount.blur()
  await expect(save).toBeEnabled()

  await page.locator('.dlg-foot .el-button', { hasText: '取消' }).first().click()
  await expect(save).toHaveCount(0)
})
