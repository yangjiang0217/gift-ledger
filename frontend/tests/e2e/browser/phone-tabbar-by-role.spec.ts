import { test, expect } from '@playwright/test'
import { loginAs } from '../lib/app'

// 回归：手机底栏中间那个凸起的「记一笔」按角色变化。
// 期望：管理员底栏有四个 Tab 加中间记账按钮；只读账号底栏仍是四个 Tab，但没有中间按钮。
test.use({ viewport: { width: 390, height: 844 }, deviceScaleFactor: 2, isMobile: true, hasTouch: true })

test('手机底栏：中间「记一笔」管理员有、只读账号没有', async ({ page }) => {
  await loginAs(page)
  await page.goto('/#/records')

  const labels = page.locator('.tabbar .tab .tlabel')
  await expect(labels.first()).toBeVisible()
  await expect.poll(async () => (await labels.allInnerTexts()).join('/')).toBe('概览/记录/对象/我的')
  await expect(page.locator('.tab-add')).toHaveCount(1)

  await loginAs(page, 'zhidu')
  await page.goto('/#/records')
  await expect(labels.first()).toBeVisible()
  await expect.poll(async () => (await labels.allInnerTexts()).join('/')).toBe('概览/记录/对象/我的')
  await expect(page.locator('.tab-add')).toHaveCount(0)
  await expect(page.locator('.tabbar.no-add')).toHaveCount(1)
})
