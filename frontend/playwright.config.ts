import { defineConfig } from '@playwright/test'

// 前端回归：跑在「演示构建」（VITE_DEMO=1，数据在 localStorage）上，不需要后端与数据库。
//   npm run e2e                       全跑
//   npm run e2e -- -g records         只跑标题含 records 的用例
//   E2E_REBUILD=1 npm run e2e         强制重新构建演示产物
//   npm run e2e -- --ui               用 Playwright 的界面看轨迹
const PORT = Number(process.env.E2E_PORT || 5191)

export default defineConfig({
  testDir: './tests/e2e/browser',
  // 用例共用一个静态服务，串行跑；并发会抢 localStorage 与演示数据
  fullyParallel: false,
  workers: 1,
  retries: 0,
  timeout: 60_000,
  expect: { timeout: 15_000 },
  reporter: [['list'], ['html', { open: 'never' }]],
  use: {
    baseURL: `http://127.0.0.1:${PORT}`,
    // 用本机已安装的浏览器，省掉 playwright install 那一套下载
    channel: process.env.E2E_CHANNEL || 'chrome',
    viewport: { width: 1440, height: 900 },
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure'
  },
  webServer: {
    // 构建演示产物 + 起静态服务，就绪后 Playwright 才开始跑
    command: 'node tests/e2e/lib/serve.mjs',
    url: `http://127.0.0.1:${PORT}`,
    reuseExistingServer: false,
    timeout: 240_000,
    stdout: 'pipe'
  }
})
