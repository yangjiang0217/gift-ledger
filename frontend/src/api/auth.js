import request from './request'
import { getDeviceId } from '../utils/deviceId'

/* 登录带上设备标识：后端按设备做失败限速，同一个出口 IP 下的不同设备才不会互相牵连 */
export const login = (data) =>
  request.post('/auth/login', data, { headers: { 'X-Device-Id': getDeviceId() } })
export const getCurrentUser = () => request.get('/auth/me')
/* 保活：只顺延 10 分钟短窗口，不延长 4 小时长窗口；失败不弹提示，交给统一拦截处理 */
export const keepAlive = () => request.get('/auth/keepalive', { silent: true })
