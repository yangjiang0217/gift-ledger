import request from './request'

export const listContacts = (keyword) => request.get('/contacts', { params: { keyword } })
export const createContact = (data) => request.post('/contacts', data)
export const updateContact = (data) => request.put('/contacts', data)
export const deleteContact = (id) => request.delete(`/contacts/${id}`)
