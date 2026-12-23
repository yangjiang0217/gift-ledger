import request from './request'

export const pageRecords = (params) => request.get('/records', { params })
export const createRecord = (data) => request.post('/records', data)
export const updateRecord = (data) => request.put('/records', data)
export const deleteRecord = (id) => request.delete(`/records/${id}`)
