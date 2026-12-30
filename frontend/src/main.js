import { createApp } from 'vue'
import ElementPlus, { ElMessage } from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import 'element-plus/dist/index.css'
import './styles/theme.css'
import App from './App.vue'
import router from './router'

const app = createApp(App)
// 中文语言包：确认框、分页、日期面板等内置文案保持中文
app.use(ElementPlus, { locale: zhCn })
app.use(router)
app.mount('#app')

/* 提示条偶发卡在离场状态：节点留在 body 下、透明却仍占位，下一条再弹出来就和它叠在一起，
   看着像“同一句提示出现了两次”。这里定时把已经收尾（离场且已全透明）的节点摘掉 */
setInterval(() => {
  document.querySelectorAll('.el-message').forEach((el) => {
    if (!el.classList.contains('el-message-fade-leave-active')) return
    if (Number(getComputedStyle(el).opacity) > 0) return
    el.remove()
  })
}, 500)

/* 同一句提示连着弹两次（连点保存、两个请求同时报同一个错）会叠成两条，看着像出了两个问题；
   两秒内相同文案只留一条，其余直接吞掉 */
const toastAt = new Map()
;['success', 'warning', 'error', 'info'].forEach((kind) => {
  const raw = ElMessage[kind]
  if (typeof raw !== 'function') return
  ElMessage[kind] = (msg, opts) => {
    const text = msg && typeof msg === 'object' ? msg.message : msg
    const key = `${kind}|${String(text)}`
    const now = Date.now()
    if (now - (toastAt.get(key) || 0) < 2000) return
    toastAt.set(key, now)
    return raw.call(ElMessage, msg, opts)
  }
})
