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
    // 本地先看一眼 exp：已经过期的 token 不用再发出去，省得每个请求各弹一次 401
    const exp = tokenExp(token)
    if (exp && exp * 1000 <= Date.now() && !String(config.url || '').includes('/auth/login')) {
      kickToLogin('登录已过期，请重新登录')
      return Promise.reject(new Error('登录已过期，请重新登录'))
    }
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

// 解析 JWT 里的 exp（秒）；演示模式那种假 token 解析不出来，返回 0 表示不参与判断
function tokenExp(token) {
  if (!token || token.split('.').length !== 3) return 0
  try {
    let b64 = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')
    while (b64.length % 4) b64 += '='
    const bytes = Uint8Array.from(atob(b64), (c) => c.charCodeAt(0))
    return Number(JSON.parse(new TextDecoder().decode(bytes)).exp) || 0
  } catch (e) {
    return 0
  }
}

// 临期兜底提醒：切后台太久、保活没跑起来时，回来后给一次“快过期了”，别等点按钮才被踢
let expiringTipToken = null
function warnIfExpiring(token) {
  const exp = tokenExp(token)
  if (!exp) return
  const left = exp * 1000 - Date.now()
  if (left > 0 && left <= 60000 && token !== expiringTipToken) {
    expiringTipToken = token
    ElMessage.warning('登录状态即将过期，请先保存当前操作')
  }
}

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

// 登录接口的报错统一交给登录页显示，拦截器不再另弹一次
function isLoginRequest(config) {
  return String(config?.url || '').includes('/auth/login')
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
    } else {
      warnIfExpiring(localStorage.getItem('token'))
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
      if (isLoginRequest(response.config)) {
        return Promise.reject(new Error(res.message || '账号或密码错误'))
      }
      kickToLogin(res.message)
      return Promise.reject(new Error(res.message || '登录状态已失效'))
    }
    // 首登必须改密：后端会拒掉除改密码以外的接口，前端把标记补上并送到改密码页
    if (res.code === 403 && String(res.message || '').includes('先修改密码')) {
      const profile = JSON.parse(localStorage.getItem('user') || '{}')
      profile.mustChangePwd = true
      localStorage.setItem('user', JSON.stringify(profile))
      if (router.currentRoute.value.path !== '/first-change') router.replace('/first-change')
      return Promise.reject(new Error(res.message))
    }
    // 登录接口的其余业务错误（被限速、密码含非法字符）同理由登录页自己提示：两处都弹会出来两条一样的
    if (isLoginRequest(response.config)) {
      return Promise.reject(new Error(res.message || '登录失败'))
    }
    // 静默请求（如保活）只在 401 时走踢人，其余错误不打扰用户
    if (!response.config?.silent) tipError(res.message || '操作失败')
    return Promise.reject(new Error(res.message || '操作失败'))
  },
  (error) => {
    const config = error.config
    if (isLoginRequest(config)) {
      // 登录页的兜底提示：网络断开、超时这类 axios 自己的英文报错换成中文，具体文案交给登录页弹
      const text =
        error.response?.data?.message ||
        (error.code === 'ECONNABORTED' ? '登录超时，请稍后再试' : '网络异常，请稍后再试')
      return Promise.reject(new Error(text))
    }
    const status = error.response?.status
    if (status === 401) {
      kickToLogin(error.response?.data?.message)
    } else if (!config?.silent) {
      tipError(error.response?.data?.message || '网络异常，请稍后再试')
    }
    return Promise.reject(error)
  }
)

export default request
