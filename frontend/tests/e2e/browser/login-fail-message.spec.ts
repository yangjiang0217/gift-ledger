import { test, expect } from '@playwright/test'
import { clearAuth } from '../lib/app'

// 回归：登录失败要在登录页原地给出原因，不能静默什么都不发生。
// 期望：填错密码 → 页面提示「账号或密码错误」且仍停在登录页；改成对的密码 → 能进账本。
test('登录：密码错了原地提示原因，改对了能进账本', async ({ page }) => {
  await page.goto('/#/login')
  await expect(page.locator('.form-card input').first()).toBeVisible({ timeout: 30_000 })

  const inputs = page.locator('.form-card input')
  await inputs.nth(0).fill('admin')
  await inputs.nth(1).fill('wrong-password')
  await page.locator('.login-btn').click()

  await expect(page.locator('.el-message__content').last()).toContainText('账号或密码错误')
  expect(page.url()).toContain('login')

  // 演示账号里点一行填入正确口令，再登录应当能进去
  await page.locator('.demo-row').first().click()
  await page.locator('.login-btn').click()
  await expect(page.locator('.shell, .app').first()).toBeVisible({ timeout: 30_000 })
  expect(page.url()).not.toContain('login')

  // 顺手守住：清掉登录态后回到登录页仍是干净的
  await clearAuth(page)
})
