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

request.interceptors.response.use(
  (response) => {
    // 备份/导出等二进制流直接返回
    if (response.data instanceof Blob) {
      return response.data
    }
    const res = response.data
    if (res.code === 200) {
      return res.data
    }
    ElMessage.error(res.message || '操作失败')
    return Promise.reject(new Error(res.message || '操作失败'))
  },
  (error) => {
    const status = error.response?.status
    if (status === 401) {
      localStorage.removeItem('token')
      localStorage.removeItem('user')
      router.replace('/login')
      ElMessage.error('登录已过期，请重新登录')
    } else {
      ElMessage.error(error.response?.data?.message || '网络异常，请稍后再试')
    }
    return Promise.reject(error)
  }
)

export default request
