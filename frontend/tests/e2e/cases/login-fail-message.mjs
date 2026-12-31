// 回归：登录失败要在登录页原地给出原因，不能静默什么都不发生。
// 期望：填错密码 → 页面提示「账号或密码错误」且仍停在登录页；改成对的密码 → 能进账本。
export const name = 'login-fail-message'
export const title = '登录：密码错了原地提示原因，改对了能进账本'
export const viewport = 'desktop'

const setInput = (page, index, value) =>
  page.ev(`(() => {
    const inputs = [...document.querySelectorAll('.form-card input')]
    const el = inputs[${index}]
    if (!el) return null
    const setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set
    el.focus()
    setter.call(el, '${value}')
    el.dispatchEvent(new Event('input', { bubbles: true }))
    el.dispatchEvent(new Event('change', { bubbles: true }))
    return el.value
  })()`)

const lastMessage = (page) =>
  page.ev(`(() => {
    const list = [...document.querySelectorAll('.el-message__content')]
    return list.length ? list[list.length - 1].textContent.trim() : null
  })()`)

const hash = (page) => page.ev(`location.hash`)

export default async function run({ page, baseUrl, shots, sleep }) {
  // 先退出登录：清掉本地登录态再整页刷新
  await page.ev(`localStorage.removeItem('token'); localStorage.removeItem('user')`)
  await page.goto(`${baseUrl}/#/login`)
  await sleep(1200)

  if (!(await setInput(page, 0, 'admin'))) throw new Error('登录页找不到账号输入框')
  await setInput(page, 1, 'wrong-password')
  await page.ev(`document.querySelector('.login-btn').click()`)
  await sleep(1600)

  const msg = await lastMessage(page)
  if (!msg || !/账号或密码错误/.test(msg)) throw new Error(`登录失败没有给出原因，提示是：${msg}`)
  if (!(await hash(page)).includes('login')) throw new Error('登录失败却被放进了账本')

  await page.shot(`${shots}/login-failed.png`)

  // 演示账号里点一行填入正确口令，再登录应当能进去
  await page.ev(`document.querySelectorAll('.demo-row')[0].click()`)
  await sleep(400)
  await page.ev(`document.querySelector('.login-btn').click()`)
  await sleep(2200)
  if ((await hash(page)).includes('login')) throw new Error('正确口令仍进不去')
  const inApp = await page.ev(`!!document.querySelector('.shell, .app')`)
  if (!inApp) throw new Error('登录成功后没进到账本外壳')
}
