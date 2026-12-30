import request from './request'

export const login = (data) => request.post('/auth/login', data)
export const getCurrentUser = () => request.get('/auth/me')
/* 保活：只顺延 10 分钟短窗口，不延长 4 小时长窗口；失败不弹提示，交给统一拦截处理 */
export const keepAlive = () => request.get('/auth/keepalive', { silent: true })
