import request from './request'

// 业务操作日志，仅管理员可查（进备份包）
export const listLogs = (params) => request.get('/logs', { params })

// 登录记录，仅管理员可查（不进备份包）
export const listAuthLogs = (params) => request.get('/logs/auth', { params })
