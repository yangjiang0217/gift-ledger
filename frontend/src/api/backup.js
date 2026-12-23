import request from './request'

/** 一键备份下载（仅管理员），返回 zip Blob */
export const downloadBackup = () =>
  request.get('/backup/download', { responseType: 'blob' })

/** 导出记录明细 Excel */
export const exportRecords = (params) =>
  request.get('/records/export', { params, responseType: 'blob' })

/** 触发浏览器保存 Blob */
export function saveBlob(blob, filename) {
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = filename
  document.body.appendChild(a)
  a.click()
  document.body.removeChild(a)
  URL.revokeObjectURL(url)
}
