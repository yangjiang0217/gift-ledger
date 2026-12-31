import { test, expect } from '@playwright/test'
import { loginAs } from '../lib/app'

// 回归：记录只作废、不物理删除。作废后默认列表里看不到，打开「显示已作废」能看到「已作废」标记，还能恢复。
// 原来的错：作废后用户以为记录丢了；或者作废只改内存、刷新又回来了。
test('往来记录：作废后默认看不到、开「显示已作废」能看到并可恢复', async ({ page }) => {
  await loginAs(page)
  await page.goto('/#/records')

  const total = async () => Number((await page.locator('.page-sub .num').innerText()).trim())
  const voidBtn = page.locator('.el-table__body .el-button', { hasText: '作废' }).first()
  // 等列表真的渲染出行内按钮，再读「共 N 笔」，否则会读到加载中的 0
  await expect(voidBtn).toBeVisible()
  await expect.poll(total).toBeGreaterThan(0)
  const before = await total()

  await voidBtn.click()
  const confirmBtn = page.locator('.el-message-box__btns .el-button--primary')
  await expect(confirmBtn).toBeVisible()
  await confirmBtn.click()

  await expect.poll(total).toBe(before - 1)
  await expect(page.locator('.void-badge')).toHaveCount(0)

  // 打开「显示已作废」，被作废的那一条要能看见并带标记
  await page.locator('.show-void .el-switch').click()
  await expect.poll(total).toBe(before)
  await expect(page.locator('.void-badge').first()).toBeVisible()

  // 恢复这一条，标记消失
  await page.locator('.el-table__body .el-button', { hasText: '恢复' }).first().click()
  await expect(confirmBtn).toBeVisible()
  await confirmBtn.click()
  await expect(page.locator('.void-badge')).toHaveCount(0)

  // 关掉「显示已作废」，条数回到作废前
  await page.locator('.show-void .el-switch').click()
  await expect.poll(total).toBe(before)
})
