import { createApp } from 'vue'
import ElementPlus from 'element-plus'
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
