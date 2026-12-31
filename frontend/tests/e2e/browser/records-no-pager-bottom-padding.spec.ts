import { test, expect } from '@playwright/test'
import { loginAs, seedRecordCount } from '../lib/app'

// 回归：手机端「往来记录」在记录不足一页、没有翻页条时，最后几条被悬浮底栏压住。
// 原来的错：底栏让位（padding-bottom: 82px）只写在 .pager-row 上，而 .pager-row 是
// v-if="total > query.pageSize"；不到一页时该节点不渲染，列表就一路铺到屏幕底，被底栏盖住。
// 期望：无翻页条时由 .list-panel 自己让出底栏高度，滚到底后最后一条完整可见。
test.use({ viewport: { width: 390, height: 844 }, deviceScaleFactor: 2, isMobile: true, hasTouch: true })

test('手机端往来记录：没有翻页条时最后一条不被底栏压住', async ({ page }) => {
  await loginAs(page)

  // 造一屏装不下的记录数，但仍小于 pageSize（20），于是不出现翻页条
  const seeded = await seedRecordCount(page, 14)
  expect(seeded).toBeGreaterThanOrEqual(12)

  await page.goto('/#/records')
  const panel = page.locator('.list-panel')
  await expect(panel).toBeVisible()
  await expect(page.locator('.m-list .m-item').first()).toBeVisible()

  // 本用例的前提：列表能滚，且没有翻页条
  await expect(page.locator('.pager-row')).toHaveCount(0)
  expect(
    await panel.evaluate((el) => el.scrollHeight > el.clientHeight + 8)
  ).toBe(true)

  await panel.evaluate((el) => {
    el.scrollTop = el.scrollHeight
  })

  const box = (sel: string) =>
    page.evaluate((s) => {
      const el = document.querySelector(s)
      if (!el) return null
      const b = el.getBoundingClientRect()
      return { top: Math.round(b.top), bottom: Math.round(b.bottom) }
    }, sel)

  const tabbar = await box('.tabbar')
  const sticky = await box('.app-sticky')
  const list = await box('.list-panel')
  const lastBottom = await page.evaluate(() => {
    const items = document.querySelectorAll('.m-list .m-item')
    if (!items.length) return null
    return Math.round(items[items.length - 1].getBoundingClientRect().bottom)
  })

  expect(tabbar, '没找到悬浮底栏（.tabbar）').not.toBeNull()
  expect(lastBottom, '列表里没有条目（.m-list .m-item）').not.toBeNull()
  expect(
    lastBottom! <= tabbar!.top,
    `最后一条被底栏压住：条目底部 ${lastBottom}px，底栏顶部 ${tabbar!.top}px`
  ).toBe(true)
  // 顺带守住顶栏不压内容
  if (sticky && list) {
    expect(list.top, `列表被顶栏压住：列表顶部 ${list.top}px，顶栏底部 ${sticky.bottom}px`).toBeGreaterThanOrEqual(
      sticky.bottom - 1
    )
  }
})
