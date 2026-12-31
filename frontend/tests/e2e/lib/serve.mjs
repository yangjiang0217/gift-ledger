// 给 e2e 用的静态服务：先把「演示构建」打到 .dist，再托管这份产物。
// 演示构建带 VITE_DEMO=1，账号与账本数据都在 localStorage 里，不连后端、不连数据库。
//   E2E_REBUILD=1  强制重新构建（默认产物在就复用，省一次构建）
//   E2E_PORT       端口，默认 5191
import fs from 'node:fs'
import http from 'node:http'
import path from 'node:path'
import { spawn } from 'node:child_process'
import { fileURLToPath } from 'node:url'

const HERE = path.dirname(fileURLToPath(import.meta.url))
const FRONTEND = path.resolve(HERE, '..', '..', '..')
const DIST = path.join(HERE, '..', '.dist')
const PORT = Number(process.env.E2E_PORT || 5191)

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

function buildDemo() {
  if (!process.env.E2E_REBUILD && fs.existsSync(path.join(DIST, 'index.html'))) return Promise.resolve()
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
    p.on('exit', (code) => (code === 0 ? resolve(undefined) : reject(new Error('构建失败：\n' + out))))
  })
}

await buildDemo()

const server = http.createServer((req, res) => {
  const url = decodeURIComponent((req.url || '/').split('?')[0])
  let file = path.join(DIST, url)
  if (!fs.existsSync(file) || fs.statSync(file).isDirectory()) file = path.join(DIST, 'index.html')
  res.writeHead(200, { 'content-type': MIME[path.extname(file)] || 'application/octet-stream' })
  fs.createReadStream(file).pipe(res)
})

server.listen(PORT, '127.0.0.1', () => console.log(`· 演示产物已就绪：http://127.0.0.1:${PORT}`))
