import request from './request'

export const pageRecords = (params) => request.get('/records', { params })
export const createRecord = (data) => request.post('/records', data)
export const updateRecord = (data) => request.put('/records', data)
/* 条目区间统计：按“第几条到第几条”汇总，和纸质账本对照用 */
export const recordRange = (params) => request.get('/records/range', { params })

/* 记录不删除，只作废/恢复：status 0 作废、1 恢复 */
export const changeRecordStatus = (id, status) =>
  request.put(`/records/${id}/status`, null, { params: { status } })

/* 借还：流水分页走记录表（recordKind=debt），余额单独算一份 */
export const pageDebts = (params) => request.get('/debts', { params })
export const debtSummary = () => request.get('/debts/summary')

/* Excel 导入：一行一笔往来，后端按手工录入的方式逐条建档记账 */
export const importRecords = (file) => {
  const form = new FormData()
  form.append('file', file)
  // 几百上千行要逐条建档、记账，给足时间，别在默认 30 秒上断掉
  return request.post('/records/import', form, { timeout: 300000 })
}
