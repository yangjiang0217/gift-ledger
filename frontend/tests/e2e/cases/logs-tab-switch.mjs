// 回归：日志页拆成「业务操作 / 登录记录」两个标签后暴露过的三个问题。
// 原来的错：① 演示数据里 /logs 没排除登录类记录，业务标签混进「登录成功」；
//          ② 搜索框提示词固定为旧文案「搜姓名、账号、详情」，跟当前标签实际匹配的字段对不上；
//          ③ 切到「登录记录」后顶栏标题仍是「操作日志」（顶栏取 route.meta.title）。
// 期望：业务标签只出业务动作、提示「搜编号、姓名或详情」；登录标签只出登录动作、
//      提示「搜账号、姓名或 IP」，且顶栏标题跟着变。
export const name = 'logs-tab-switch'
export const title = '日志页：两标签各管各的记录，搜索提示与顶栏标题随标签切换'
export const viewport = 'desktop'

const PH = (page) => page.ev(`(() => { const i = document.querySelector('.f-key input'); return i ? i.getAttribute('placeholder') : null })()`)
const ACTS = (page) => page.ev(`[...document.querySelectorAll('.log-row .act')].map(e => e.textContent.trim())`)
const TITLE = (page) => page.ev(`(() => { const t = document.querySelector('.top-title'); return t ? t.textContent.trim() : null })()`)

export default async function run({ page, baseUrl, shots, sleep }) {
  await page.goto(`${baseUrl}/#/logs`)
  await sleep(900)

  const bizActs = await ACTS(page)
  if (!bizActs.length) throw new Error('业务标签下没有任何日志行，演示数据没起来')
  const leaked = bizActs.filter((a) => /登录|锁定/.test(a))
  if (leaked.length) throw new Error(`业务标签混进了登录类记录：${leaked.join('、')}`)
  const bizPh = await PH(page)
  if (!bizPh || !bizPh.includes('编号') || bizPh.includes('账号')) {
    throw new Error(`业务标签的搜索提示不对：${bizPh}`)
  }
  if ((await TITLE(page)) !== '操作日志') throw new Error(`业务标签顶栏标题不对：${await TITLE(page)}`)

  await page.ev(`[...document.querySelectorAll('.log-tabs button')].find(b => b.textContent.trim() === '登录记录').click()`)
  await sleep(900)

  const authActs = await ACTS(page)
  if (!authActs.length) throw new Error('登录标签下没有任何日志行')
  const wrong = authActs.filter((a) => !/登录|锁定/.test(a))
  if (wrong.length) throw new Error(`登录标签混进了业务动作：${wrong.join('、')}`)
  const authPh = await PH(page)
  if (!authPh || !authPh.includes('账号') || authPh.includes('详情')) {
    throw new Error(`登录标签的搜索提示不对：${authPh}`)
  }
  if ((await TITLE(page)) !== '登录记录') throw new Error(`登录标签顶栏标题不对：${await TITLE(page)}`)

  await page.shot(`${shots}/logs-tab-auth.png`)

  // 切回业务标签，标题与提示要还原
  await page.ev(`[...document.querySelectorAll('.log-tabs button')].find(b => b.textContent.trim() === '业务操作').click()`)
  await sleep(900)
  if ((await TITLE(page)) !== '操作日志') throw new Error('切回业务标签后顶栏标题没还原')
  const backPh = await PH(page)
  if (!backPh.includes('编号')) throw new Error(`切回业务标签后搜索提示没还原：${backPh}`)
}
