import { test, expect, type Page } from '@playwright/test'
import { loginAs, DEMO_DB_PREFIX } from '../lib/app'

// 回归：手机端「整页不滚、只有列表滚」的页面（.app-main.no-scroll）里，悬浮底栏是 fixed 的、
// 不占布局高度，列表滚到底时最后一条会落到它下面。每页都得自己给底栏让出高度。
// 这里逐个页把列表撑到一屏装不下，滚到底后比对「最后一条的底」与「底栏的顶」。

test.use({ viewport: { width: 390, height: 844 }, deviceScaleFactor: 2, isMobile: true, hasTouch: true })

/** 往演示库里塞够数量的对象/流水/日志，专门用来把列表撑长 */
async function growList(page: Page, table: 'contacts' | 'records' | 'logs', target: number): Promise<number> {
  return page.evaluate(
    ({ prefix, table, target }) => {
      const key = Object.keys(localStorage).find((k) => k.startsWith(prefix))
      if (!key) return -1
      const db = JSON.parse(localStorage.getItem(key) || '{}')
      const src = db[table]
      if (!Array.isArray(src) || !src.length) return -2
      const base = src.slice()
      let seq = Number((db.seq && db.seq[table]) || src.length + 1)
      while (db[table].length < target) {
        const tpl = base[db[table].length % base.length]
        seq += 1
        db[table].push({ ...tpl, id: seq })
      }
      if (db.seq) db.seq[table] = seq
      localStorage.setItem(key, JSON.stringify(db))
      return db[table].length
    },
    { prefix: DEMO_DB_PREFIX, table, target }
  )
}

async function box(page: Page, sel: string) {
  return page.evaluate((s) => {
    const el = document.querySelector(s)
    if (!el) return null
    const b = el.getBoundingClientRect()
    return { top: Math.round(b.top), bottom: Math.round(b.bottom) }
  }, sel)
}

/** 滚到列表底部，断言最后一条完整露在底栏上方、也不被顶栏压住 */
async function assertClearOfChrome(page: Page, scrollSel: string, itemSel: string) {
  const scroller = page.locator(scrollSel)
  await expect(scroller).toBeVisible()
  await expect(page.locator(itemSel).first()).toBeVisible({ timeout: 15_000 })

  expect(await scroller.evaluate((el) => el.scrollHeight > el.clientHeight + 8), '列表没滚起来，撑不到底栏').toBe(true)

  // 顶栏不压内容：滚动区自己的上沿要在顶栏下沿之下（滚之前量，滚过之后第一条已经上去）
  const sticky = await box(page, '.app-sticky')
  const scrollerBox = await box(page, scrollSel)
  if (sticky && scrollerBox) {
    expect(scrollerBox.top, `列表被顶栏压住：列表顶部 ${scrollerBox.top}px，顶栏底部 ${sticky.bottom}px`).toBeGreaterThanOrEqual(
      sticky.bottom - 1
    )
  }

  await scroller.evaluate((el) => {
    el.scrollTop = el.scrollHeight
  })
  // 列表高度可能在首屏渲染后才稳定，滚两次确保真的到底
  await page.waitForTimeout(120)
  await scroller.evaluate((el) => {
    el.scrollTop = el.scrollHeight
  })
  await page.waitForTimeout(120)

  const tabbar = await box(page, '.tabbar')
  expect(tabbar, '没找到悬浮底栏（.tabbar）').not.toBeNull()

  const lastBottom = await page.evaluate((s) => {
    const items = document.querySelectorAll(s)
    if (!items.length) return null
    return Math.round(items[items.length - 1].getBoundingClientRect().bottom)
  }, itemSel)
  expect(lastBottom, `列表里没有条目（${itemSel}）`).not.toBeNull()

  expect(
    lastBottom! <= tabbar!.top,
    `最后一条被底栏压住：条目底部 ${lastBottom}px，底栏顶部 ${tabbar!.top}px`
  ).toBe(true)
}

test('手机端对象页：卡片铺满屏、滚到底最后一张不被底栏压住', async ({ page }) => {
  await loginAs(page)
  expect(await growList(page, 'contacts', 14)).toBeGreaterThanOrEqual(14)

  await page.goto('/#/contacts')
  await assertClearOfChrome(page, '.grid', '.person-card')
})

test('手机端借还页：流水铺满屏、滚到底最后一笔不被底栏压住', async ({ page }) => {
  await loginAs(page)
  // 流水里借还只占一部分：撑到 60 条，借还侧才有一屏多、且仍不到一页（20）的条数
  expect(await growList(page, 'records', 60)).toBeGreaterThanOrEqual(60)

  await page.goto('/#/debts')
  await assertClearOfChrome(page, '.list-panel', '.m-list .m-item')
})

test('手机端日志页：日志铺满屏、滚到底最后一条不被底栏压住', async ({ page }) => {
  await loginAs(page)
  expect(await growList(page, 'logs', 30)).toBeGreaterThanOrEqual(30)

  await page.goto('/#/logs')
  await assertClearOfChrome(page, '.log-panel', '.log-row')
})
