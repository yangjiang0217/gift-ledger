import { defineConfig } from 'vitest/config'
import vue from '@vitejs/plugin-vue'

// 前端单测分两档，一条命令跑完：
// - tests/unit/*.spec.js：纯逻辑，环境 node，跑几十毫秒；
// - tests/unit/components/*.spec.js：挂载 .vue 组件，环境 happy-dom，用来验界面接线和
//   与 Element Plus 的交互（保存置灰、提示语、弹层开合）；浏览器真行为仍归 Playwright。
export default defineConfig({
  plugins: [vue()],
  test: {
    include: ['tests/unit/**/*.spec.js'],
    environment: 'node',
    environmentMatchGlobs: [['tests/unit/components/**', 'happy-dom']],
    setupFiles: ['tests/unit/components/setup.js']
  }
})
