// 回归：手机端「往来记录」在记录不足一页、没有翻页条时，最后几条被悬浮底栏压住。
// 原来的错：底栏让位（padding-bottom: 82px）只写在 .pager-row 上，而 .pager-row 是
// v-if="total > query.pageSize"；不到一页时该节点不渲染，列表就一路铺到屏幕底，被底栏盖住。
// 期望：无翻页条时由 .list-panel 自己让出底栏高度，滚到底后最后一条完整可见。
export const name = 'records-no-pager-bottom-padding'
export const title = '手机端往来记录：没有翻页条时最后一条不被底栏压住'
export const viewport = 'phone'

export default async function run({ page, baseUrl, shots, sleep }) {
  // 造一屏装不下的记录数，但仍小于 pageSize（20），于是不出现翻页条
  const seeded = await page.ev(`(() => {
    const k = Object.keys(localStorage).find(x => x.startsWith('gift_ledger_demo_db'))
    if (!k) return -1
    const db = JSON.parse(localStorage.getItem(k))
    db.records = db.records.slice(0, 14)
    localStorage.setItem(k, JSON.stringify(db))
    return db.records.length
  })()`)
  if (seeded < 12) throw new Error(`演示数据不够，构造不出场景（records=${seeded}）`)

  await page.goto(`${baseUrl}/#/records`)
  await sleep(800)

  const before = await page.ev(`(() => {
    const p = document.querySelector('.list-panel')
    if (!p) return null
    return { scrollable: p.scrollHeight > p.clientHeight + 8, pagerVisible: !!document.querySelector('.pager-row') }
  })()`)
  if (!before) throw new Error('没找到往来记录列表（.list-panel）')
  if (before.pagerVisible) throw new Error('本用例要求无翻页条，但翻页条出现了，说明记录数超了一页')
  if (!before.scrollable) throw new Error('列表没撑出滚动，场景不成立，检查造的记录数')

  await page.ev(`(() => { const p = document.querySelector('.list-panel'); p.scrollTop = p.scrollHeight; return p.scrollTop })()`)
  await sleep(500)

  const m = await page.ev(`(() => {
    const box = (s) => { const e = document.querySelector(s); if (!e) return null; const b = e.getBoundingClientRect(); return { top: Math.round(b.top), bottom: Math.round(b.bottom) } }
    const items = document.querySelectorAll('.m-list .m-item')
    const last = items.length ? items[items.length - 1].getBoundingClientRect() : null
    const p = document.querySelector('.list-panel')
    return {
      viewportH: window.innerHeight,
      tabbar: box('.tabbar'),
      sticky: box('.app-sticky'),
      list: box('.list-panel'),
      lastItemBottom: last ? Math.round(last.bottom) : null,
      itemCount: items.length,
      panelPadBottom: getComputedStyle(p).paddingBottom
    }
  })()`)

  await page.shot(`${shots}/records-no-pager-bottom-padding.png`)

  if (!m.tabbar) throw new Error('没找到悬浮底栏（.tabbar）')
  if (m.lastItemBottom == null) throw new Error('列表里没有条目（.m-list .m-item）')
  if (m.lastItemBottom > m.tabbar.top) {
    throw new Error(
      `最后一条被底栏压住：条目底部 ${m.lastItemBottom}px，底栏顶部 ${m.tabbar.top}px（列表 padding-bottom=${m.panelPadBottom}）`
    )
  }
  // 顺带守住顶栏不压内容（本轮 --app-h 视口高度修正的回归点）
  if (m.sticky && m.list.top < m.sticky.bottom - 1) {
    throw new Error(`列表被顶栏压住：列表顶部 ${m.list.top}px，顶栏底部 ${m.sticky.bottom}px`)
  }
}
