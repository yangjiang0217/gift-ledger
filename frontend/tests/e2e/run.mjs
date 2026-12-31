// 前端 e2e 回归：把修过的 bug 固化成用例，防止功能回退。
//   npm run e2e            全跑
//   npm run e2e -- --only records   只跑文件名含 records 的用例
//   npm run e2e -- --rebuild        强制重新构建演示产物
// 用例跑在「演示构建」（VITE_DEMO=1，数据在 localStorage）上，不需要后端与数据库。
import fs from 'node:fs'
import path from 'node:path'
import { spawn } from 'node:child_process'
import { fileURLToPath } from 'node:url'
import { serve, findChrome, launchBrowser, loginDemo, sleep } from './lib/harness.mjs'

const HERE = path.dirname(fileURLToPath(import.meta.url))
const FRONTEND = path.resolve(HERE, '..', '..')
const DIST = path.join(HERE, '.dist')
const SHOTS = path.join(HERE, '.shots')
const PORT = Number(process.env.E2E_PORT || 5191)
const CDP = Number(process.env.E2E_CDP || 9341)

const argv = process.argv.slice(2)
const only = argv.includes('--only') ? argv[argv.indexOf('--only') + 1] : null
const rebuild = argv.includes('--rebuild')

function buildDemo() {
  if (!rebuild && fs.existsSync(path.join(DIST, 'index.html'))) return Promise.resolve()
  console.log('· 构建演示产物（VITE_DEMO=1）…')
  // 直接调 vite，不绕 npm/cmd，Windows 下少一层转义
  const vite = path.join(FRONTEND, 'node_modules', 'vite', 'bin', 'vite.js')
  return new Promise((resolve, reject) => {
    const p = spawn(process.execPath, [vite, 'build', '--outDir', DIST, '--base', '/'], {
      cwd: FRONTEND,
      env: { ...process.env, VITE_DEMO: '1' },
      stdio: ['ignore', 'pipe', 'pipe']
    })
    let out = ''
    p.stdout.on('data', (d) => (out += d))
    p.stderr.on('data', (d) => (out += d))
    p.on('error', reject)
    p.on('exit', (code) => (code === 0 ? resolve() : reject(new Error('构建失败：\n' + out))))
  })
}

const cases = fs.readdirSync(path.join(HERE, 'cases'))
  .filter((f) => f.endsWith('.mjs'))
  .filter((f) => !only || f.includes(only))
  .sort()

if (!cases.length) {
  console.error('没有匹配到用例：' + (only || '全部'))
  process.exit(1)
}

await buildDemo()
fs.rmSync(path.join(HERE, '.profile'), { recursive: true, force: true })
fs.mkdirSync(SHOTS, { recursive: true })

const server = await serve(DIST, PORT)
const browser = await launchBrowser({
  chromePath: findChrome(),
  cdpPort: CDP,
  profileDir: path.join(HERE, '.profile')
})
const baseUrl = `http://127.0.0.1:${PORT}`

let failed = 0
for (const f of cases) {
  const mod = await import(`./cases/${f}`)
  const name = mod.name || f.replace(/\.mjs$/, '')
  const page = await browser.newPage()
  try {
    if (mod.viewport === 'phone') await page.init({ width: 390, height: 844, dsf: 2, mobile: true })
    else await page.init({ width: 1440, height: 900 })
    await loginDemo(page, baseUrl)
    await mod.default({ page, baseUrl, shots: SHOTS, sleep })
    console.log(`✓ ${name}　${mod.title || ''}`)
  } catch (e) {
    failed++
    console.log(`✗ ${name}　${mod.title || ''}`)
    console.log('   ' + String(e.message).split('\n').join('\n   '))
    try { await page.shot(path.join(SHOTS, `fail-${name}.png`)) } catch (e2) {}
  } finally {
    page.close()
  }
}

browser.close()
server.close()
console.log(failed ? `\n${failed} 条用例失败` : `\n${cases.length} 条用例全部通过`)
process.exit(failed ? 1 : 0)
