import request from './request'

export const overview = () => request.get('/stats/overview')

/* 对象可能上千，默认只取往来最大的若干个；传 ids 时只统计这些对象 */
export const byContact = (params) => request.get('/stats/by-contact', { params })

/* 按事由 / 按类型：有限维度，数量不随对象增长 */
export const byReason = (params) => request.get('/stats/by-reason', { params })
export const byCategory = (params) => request.get('/stats/by-category', { params })

export const byMonth = () => request.get('/stats/by-month')
export const byYear = () => request.get('/stats/by-year')
