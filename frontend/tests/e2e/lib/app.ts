import { expect, type Page } from '@playwright/test'

/** 演示数据在 localStorage 里的键前缀 */
export const DEMO_DB_PREFIX = 'gift_ledger_demo_db'

/** 桌面外壳是 .shell，手机外壳是 .app，两种都算「已经进了账本」 */
export const APP_SHELL = '.shell, .app'

export async function currentUser(page: Page): Promise<string> {
  return page.evaluate(() => {
    try {
      return JSON.parse(localStorage.getItem('user') || '{}').username || ''
    } catch {
      return ''
    }
  })
}

export async function clearAuth(page: Page): Promise<void> {
  await page.evaluate(() => {
    localStorage.removeItem('token')
    localStorage.removeItem('user')
  })
}

/**
 * 演示模式登录：点演示账号那一行，再点「登录」。
 * 每个用例是独立的浏览器上下文，localStorage 不会串，所以这里只管按账号登进去。
 */
export async function loginAs(page: Page, account = 'admin'): Promise<void> {
  await page.goto('/#/login')
  await expect(page.locator('.demo-row, ' + APP_SHELL).first()).toBeVisible({ timeout: 30_000 })

  // 已经用目标账号登着就直接用，省一次来回
  if ((await currentUser(page)) === account && (await page.locator(APP_SHELL).count()) > 0) {
    return
  }

  await clearAuth(page)
  await page.goto('/#/login')

  const row = page.locator('.demo-row', { hasText: account }).first()
  await expect(row).toBeVisible({ timeout: 30_000 })
  await row.click()
  await page.locator('.login-btn').click()
  await expect(page.locator(APP_SHELL).first()).toBeVisible({ timeout: 30_000 })
  expect(await currentUser(page)).toBe(account)
}

/** 把演示账本里的记录条数截到 n 条，用来构造「一屏装不下但仍不到一页」的场景 */
export async function seedRecordCount(page: Page, n: number): Promise<number> {
  return page.evaluate(
    ({ prefix, count }) => {
      const key = Object.keys(localStorage).find((k) => k.startsWith(prefix))
      if (!key) return -1
      const db = JSON.parse(localStorage.getItem(key) || '{}')
      if (!Array.isArray(db.records)) return -2
      db.records = db.records.slice(0, count)
      localStorage.setItem(key, JSON.stringify(db))
      return db.records.length
    },
    { prefix: DEMO_DB_PREFIX, count: n }
  )
}
