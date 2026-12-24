import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { viteSingleFile } from 'vite-plugin-singlefile'

// VITE_SINGLE_FILE=1 时打成单文件 HTML（JS/CSS 全部内联），
// 供静态托管到无法保留多文件相对路径的 CDN 预览使用；生产部署仍用默认多文件输出。
const singleFile = process.env.VITE_SINGLE_FILE === '1'

export default defineConfig({
  plugins: singleFile ? [vue(), viteSingleFile()] : [vue()],
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: 'http://127.0.0.1:8088',
        changeOrigin: true
      }
    }
  },
  build: {
    outDir: '../nginx/html',
    emptyOutDir: true,
    cssCodeSplit: !singleFile
  }
})
