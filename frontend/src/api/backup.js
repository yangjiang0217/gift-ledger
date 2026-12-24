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
  a.rel = 'noopener'
  document.body.appendChild(a)
  a.click()
  document.body.removeChild(a)
  // 立刻 revoke 会让部分浏览器（尤其手机端）拿到空文件或被截断，等下载真正开始再释放
  setTimeout(() => URL.revokeObjectURL(url), 5000)
}
