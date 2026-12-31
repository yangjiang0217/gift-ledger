import { test, expect } from '@playwright/test'
import { loginAs } from '../lib/app'

// 回归：日志页拆成「业务操作 / 登录记录」两个标签后暴露过的三个问题。
// 原来的错：① 演示数据里 /logs 没排除登录类记录，业务标签混进「登录成功」；
//          ② 搜索框提示词固定为旧文案「搜姓名、账号、详情」，跟当前标签实际匹配的字段对不上；
//          ③ 切到「登录记录」后顶栏标题仍是「操作日志」（顶栏取 route.meta.title）。
// 期望：业务标签只出业务动作、提示「搜编号、姓名或详情」；登录标签只出登录动作、
//      提示「搜账号、姓名或 IP」，且顶栏标题跟着变。
test('日志页：两标签各管各的记录，搜索提示与顶栏标题随标签切换', async ({ page }) => {
  await loginAs(page)
  await page.goto('/#/logs')

  const acts = page.locator('.log-row .act')
  await expect(acts.first()).toBeVisible()
  await expect(acts.filter({ hasText: /登录|锁定/ })).toHaveCount(0)

  const placeholder = page.locator('.f-key input')
  await expect(placeholder).toHaveAttribute('placeholder', /编号/)
  await expect(placeholder).not.toHaveAttribute('placeholder', /账号/)
  await expect(page.locator('.top-title')).toHaveText('操作日志')

  await page.locator('.log-tabs button', { hasText: '登录记录' }).click()
  await expect(page.locator('.top-title')).toHaveText('登录记录')
  await expect(acts.first()).toBeVisible()
  await expect(acts.filter({ hasNotText: /登录|锁定/ })).toHaveCount(0)
  await expect(placeholder).toHaveAttribute('placeholder', /账号/)
  await expect(placeholder).not.toHaveAttribute('placeholder', /详情/)

  // 切回业务标签，标题与提示要还原
  await page.locator('.log-tabs button', { hasText: '业务操作' }).click()
  await expect(page.locator('.top-title')).toHaveText('操作日志')
  await expect(placeholder).toHaveAttribute('placeholder', /编号/)
})
