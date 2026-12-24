import request from './request'

// 操作日志，仅管理员可查
export const listLogs = (params) => request.get('/logs', { params })
