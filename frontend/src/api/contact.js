import request from './request'

/* 对象列表：分页，keyword 同时匹配姓名与地址 */
export const pageContacts = (params) => request.get('/contacts', { params })

/* 下拉远程检索：只取前若干条 */
export const contactOptions = (keyword, limit = 20) =>
  request.get('/contacts/options', { params: { keyword, limit } })

/* 按 id 取一位对象：从对象页跳进记录页时用 */
export const getContact = (id) => request.get(`/contacts/${id}`)

export const createContact = (data) => request.post('/contacts', data)
export const updateContact = (data) => request.put('/contacts', data)
/* 对象不删除，只停用/恢复：status 0 停用、1 启用 */
export const changeContactStatus = (id, status) =>
  request.put(`/contacts/${id}/status`, null, { params: { status } })
