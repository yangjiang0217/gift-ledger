import axios from 'axios'
import { ElMessage } from 'element-plus'
import router from '../router'
import { DEMO_MODE, createDemoAdapter } from '../mock/demoAdapter'

// 默认同源 /api；静态资源与后端分离部署时用 VITE_API_BASE 指定完整地址
const request = axios.create({
  baseURL: import.meta.env.VITE_API_BASE || '/api',
  timeout: 30000
})

// 演示构建（VITE_DEMO=1）时由浏览器内置数据层应答，不发起网络请求
if (DEMO_MODE) {
  request.defaults.adapter = createDemoAdapter()
}

request.interceptors.request.use((config) => {
  const token = localStorage.getItem('token')
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

// 进页时几个接口并发，撞上同一个错会各弹一次、叠成好几条一样的提示；同文案在短窗口内只弹一次
const recentTips = new Map()
function tipError(message) {
  const text = message || '操作失败'
  const now = Date.now()
  for (const [key, at] of recentTips) {
    if (now - at > 10000) recentTips.delete(key)
  }
  if (now - (recentTips.get(text) || 0) < 2000) return
  recentTips.set(text, now)
  ElMessage.error(text)
}

// 登录态失效：清掉本地凭证、回登录页，提示用后端的原话（密码已修改、账号已停用等）
let kickedToken = null
function kickToLogin(message) {
  const token = localStorage.getItem('token')
  const current = router.currentRoute.value
  localStorage.removeItem('token')
  localStorage.removeItem('user')
  // 带上当前页，重新登录后回到刚才看的地方，不用自己再点一遍
  const back = current && current.path !== '/login' ? current.fullPath : null
  router.replace(back ? { path: '/login', query: { redirect: back } } : '/login')
  // 同一枚失效 token 只提示一次：并发的好几个请求都会走到这里
  if (token && token === kickedToken) return
  kickedToken = token
  tipError(message || '登录状态已失效，请重新登录')
}

request.interceptors.response.use(
  (response) => {
    // 后端在 token 快到期时换发了一个新的，拿到就替换，页面不用重新登录
    const renewed = response.headers?.['x-refresh-token']
    if (renewed) {
      localStorage.setItem('token', renewed)
    }
    // 备份/导出等二进制流直接返回
    if (response.data instanceof Blob) {
      return response.data
    }
    const res = response.data
    if (res.code === 200) {
      return res.data
    }
    // 后端把业务错误包在 HTTP 200 里，登录态失效也走这条路，必须在这里一并处理
    if (res.code === 401) {
      // 登录接口返回的 401 是「账号或密码不对」，不是登录态失效；照踢人那一套处理会把提示吞掉，交给登录页自己提示
      if (String(response.config?.url || '').includes('/auth/login')) {
        return Promise.reject(new Error(res.message || '账号或密码错误'))
      }
      kickToLogin(res.message)
      return Promise.reject(new Error(res.message || '登录状态已失效'))
    }
    tipError(res.message || '操作失败')
    return Promise.reject(new Error(res.message || '操作失败'))
  },
  (error) => {
    const status = error.response?.status
    if (status === 401) {
      kickToLogin(error.response?.data?.message)
    } else {
      tipError(error.response?.data?.message || '网络异常，请稍后再试')
    }
    return Promise.reject(error)
  }
)

export default request
