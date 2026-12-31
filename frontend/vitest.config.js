import { defineConfig } from 'vitest/config'

// 纯逻辑单测：只跑 tests/unit 下的 .spec.js，浏览器行为归 Playwright（tests/e2e）。
// 这些用例不碰 DOM、不需要打包演示数据，所以环境用 node，跑得比 e2e 快得多。
export default defineConfig({
  test: {
    include: ['tests/unit/**/*.spec.js'],
    environment: 'node'
  }
})
