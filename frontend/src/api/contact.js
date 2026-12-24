import request from './request'

/* 对象列表：分页，keyword 同时匹配姓名与地址 */
export const pageContacts = (params) => request.get('/contacts', { params })

/* 下拉远程检索：只取前若干条 */
export const contactOptions = (keyword, limit = 20) =>
  request.get('/contacts/options', { params: { keyword, limit } })

export const createContact = (data) => request.post('/contacts', data)
export const updateContact = (data) => request.put('/contacts', data)
export const deleteContact = (id) => request.delete(`/contacts/${id}`)
