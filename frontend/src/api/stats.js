import request from './request'

export const overview = () => request.get('/stats/overview')
export const byContact = () => request.get('/stats/by-contact')
export const byMonth = () => request.get('/stats/by-month')
