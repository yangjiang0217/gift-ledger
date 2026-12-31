import http from 'node:http'
import fs from 'node:fs'
import path from 'node:path'
import { spawn } from 'node:child_process'

export const sleep = (ms) => new Promise((r) => setTimeout(r, ms))

const MIME = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'text/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.ico': 'image/x-icon',
  '.woff2': 'font/woff2',
  '.json': 'application/json'
}

// 静态托管一份构建产物
export function serve(root, port) {
  const server = http.createServer((req, res) => {
    let f = path.join(root, decodeURIComponent(req.url.split('?')[0]))
    if (!fs.existsSync(f) || fs.statSync(f).isDirectory()) f = path.join(root, 'index.html')
    res.writeHead(200, { 'content-type': MIME[path.extname(f)] || 'application/octet-stream' })
    fs.createReadStream(f).pipe(res)
  })
  return new Promise((resolve) => server.listen(port, '127.0.0.1', () => resolve(server)))
}

// 找本机 Chrome：优先 E2E_CHROME，其次各系统常见位置
export function findChrome() {
  const cands = [
    process.env.E2E_CHROME,
    'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe',
    'C:\\Program Files (x86)\\Google\\Chrome\\Application\\chrome.exe',
    '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome',
    '/usr/bin/google-chrome',
    '/usr/bin/chromium'
  ].filter(Boolean)
  for (const c of cands) if (fs.existsSync(c)) return c
  throw new Error('找不到 Chrome，可用环境变量 E2E_CHROME 指定可执行文件路径')
}

// 起一个 headless Chrome 并通过 CDP 驱动页面；不依赖 playwright / puppeteer
export async function launchBrowser({ chromePath, cdpPort, profileDir }) {
  const chrome = spawn(chromePath, [
    '--headless=new',
    '--disable-gpu',
    '--no-first-run',
    '--no-default-browser-check',
    '--hide-scrollbars',
    `--remote-debugging-port=${cdpPort}`,
    `--user-data-dir=${profileDir}`,
    'about:blank'
  ], { stdio: 'ignore' })

  const base = `http://127.0.0.1:${cdpPort}`
  for (let i = 0; i < 80; i++) {
    try {
      await (await fetch(`${base}/json/version`)).json()
      return {
        async newPage() {
          const t = await (await fetch(`${base}/json/new?about:blank`, { method: 'PUT' })).json()
          return createPage(t.webSocketDebuggerUrl)
        },
        close() {
          try { chrome.kill() } catch (e) {}
        }
      }
    } catch (e) {}
    await sleep(250)
  }
  chrome.kill()
  throw new Error('Chrome 调试端口没起来')
}

function createPage(wsUrl) {
  const ws = new WebSocket(wsUrl)
  let id = 0
  const pending = new Map()
  const ready = new Promise((r) => (ws.onopen = r))
  ws.onmessage = (e) => {
    const m = JSON.parse(e.data)
    if (m.id && pending.has(m.id)) { pending.get(m.id)(m); pending.delete(m.id) }
  }
  function send(method, params = {}) {
    const mid = ++id
    ws.send(JSON.stringify({ id: mid, method, params }))
    return new Promise((res, rej) => {
      pending.set(mid, (m) => (m.error ? rej(new Error(`${method}: ${JSON.stringify(m.error)}`)) : res(m.result)))
      setTimeout(() => pending.has(mid) && rej(new Error(`${method} 超时`)), 30000)
    })
  }
  const page = {
    async init({ width = 1440, height = 900, dsf = 1, mobile = false } = {}) {
      await ready
      await send('Page.enable')
      await send('Runtime.enable')
      await page.metrics({ width, height, dsf, mobile })
      return page
    },
    metrics({ width, height, dsf = 1, mobile = false }) {
      return send('Emulation.setDeviceMetricsOverride', { width, height, deviceScaleFactor: dsf, mobile, screenWidth: width, screenHeight: height })
        .then(() => (mobile ? send('Emulation.setTouchEmulationEnabled', { enabled: true, maxTouchPoints: 5 }) : null))
    },
    ev(expression) {
      return send('Runtime.evaluate', { expression, returnByValue: true, awaitPromise: true })
        .then((r) => { if (r.exceptionDetails) throw new Error(r.exceptionDetails.text + ' ' + (r.exceptionDetails.exception?.description || '')); return r.result.value })
    },
    async goto(url, wait = 2600) {
      await send('Page.navigate', { url })
      await sleep(wait)
    },
    async shot(file) {
      const r = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: false })
      fs.mkdirSync(path.dirname(file), { recursive: true })
      fs.writeFileSync(file, Buffer.from(r.data, 'base64'))
    },
    close() { try { ws.close() } catch (e) {} }
  }
  return page
}

// 演示模式登录：点一个演示账号（默认第一个，即管理员），再点「登录」
// 页面首屏渲染快慢不一，这里轮询等元素出现，不用固定等待时间，省得偶发「没有演示账号列表」
export async function waitFor(page, expression, { timeout = 12000, step = 200 } = {}) {
  const deadline = Date.now() + timeout
  while (Date.now() < deadline) {
    if (await page.ev(expression)) return true
    await sleep(step)
  }
  return false
}

const currentUser = (page) =>
  page.ev(`(() => { try { return JSON.parse(localStorage.getItem('user') || '{}').username || '' } catch (e) { return '' } })()`)

export async function loginDemo(page, baseUrl, { account = 'admin' } = {}) {
  await page.goto(`${baseUrl}/#/login`, 600)
  let ready = await waitFor(page, `!!document.querySelector('.demo-row, .shell, .app')`)
  if (!ready) throw new Error('登录页等了 12 秒还没渲染出来，演示构建可能没生效')

  // 上一个用例可能停在别的账号上（同一个浏览器配置共用 localStorage），先退干净再按要求的账号登
  if ((await currentUser(page)) !== account) {
    await page.ev(`localStorage.removeItem('token'); localStorage.removeItem('user')`)
    await page.goto(`${baseUrl}/#/login`, 600)
    ready = await waitFor(page, `!!document.querySelector('.demo-row, .shell, .app')`)
    if (!ready) throw new Error('退出登录后登录页没渲染出来')
  }

  const clicked = await page.ev(`(() => {
    const rows = [...document.querySelectorAll('.demo-row')]
    if (!rows.length) return 'no-row'
    const row = rows.find(r => r.textContent.includes('${account}')) || rows[0]
    row.click(); return row.textContent.trim().slice(0, 20)
  })()`)
  if (clicked === 'no-row') {
    // 已经是这个账号登录着，登录页会直接跳走
    const loggedIn = await page.ev(`!!document.querySelector('.shell, .app')`)
    if (loggedIn && (await currentUser(page)) === account) return
    throw new Error(`登录页没有演示账号列表，或当前账号不是 ${account}`)
  }
  await sleep(500)
  await page.ev(`[...document.querySelectorAll('button')].find(b => b.textContent.trim() === '登录').click()`)
  const entered = await waitFor(page, `!!document.querySelector('.shell, .app')`, { timeout: 12000 })
  if (!entered) throw new Error('点了登录 12 秒还没进到账本外壳')
  await sleep(800)
}
