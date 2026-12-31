/*
 * 日志页的口径：动作标签、颜色分组、时间拆分、空列表文案、标签页顶部说明。
 * 这些原来都写在 Logs.vue 里，抽出来单测——改标签表或改颜色分组不用再开浏览器。
 */

/* 日志里可能出现过的动作，用来给每行打标签（历史库里还有删除留下的旧日志） */
export const ACTION_LABELS = [
  { value: 'AUTH_LOGIN', label: '登录成功' },
  { value: 'AUTH_LOGIN_FAIL', label: '登录失败' },
  { value: 'AUTH_LOGIN_LOCK', label: '登录锁定' },
  { value: 'RECORD_CREATE', label: '新增往来' },
  { value: 'RECORD_UPDATE', label: '修改往来' },
  { value: 'RECORD_VOID', label: '作废往来' },
  { value: 'RECORD_RESTORE', label: '恢复往来' },
  { value: 'RECORD_DELETE', label: '删除往来（旧）' },
  { value: 'RECORD_EXPORT', label: '导出往来' },
  { value: 'RECORD_IMPORT', label: '导入往来' },
  { value: 'CONTACT_CREATE', label: '新增对象' },
  { value: 'CONTACT_UPDATE', label: '修改对象' },
  { value: 'CONTACT_DISABLE', label: '停用对象' },
  { value: 'CONTACT_ENABLE', label: '启用对象' },
  { value: 'USER_CREATE', label: '新增账号' },
  { value: 'USER_UPDATE', label: '修改账号' },
  { value: 'USER_DISABLE', label: '停用账号' },
  { value: 'USER_ENABLE', label: '启用账号' },
  { value: 'USER_RESET_PASSWORD', label: '重置密码' },
  { value: 'PROFILE_UPDATE', label: '改个人信息' },
  { value: 'PASSWORD_CHANGE', label: '改本人密码' },
  { value: 'BACKUP_DOWNLOAD', label: '下载备份' },
  { value: 'SYSTEM_NOTE', label: '系统说明' }
]

/* 登录类单列一档：只在「登录记录」标签里出现，业务标签不再混进登录流水 */
export const AUTH_CODES = ['AUTH_LOGIN', 'AUTH_LOGIN_FAIL', 'AUTH_LOGIN_LOCK']

/*
 * 筛选里的动作选项：往来现在只作废、不删除，「删除往来」这条留着只会误导，
 * 只在标签上给旧日志显示；登录三类与业务动作分表，各自只列自己的。
 */
export function actionOptions(type = 'biz') {
  const isAuth = type === 'auth'
  return ACTION_LABELS.filter((a) => {
    if (a.value === 'RECORD_DELETE') return false
    return isAuth ? AUTH_CODES.includes(a.value) : !AUTH_CODES.includes(a.value)
  })
}

/* 未知动作码原样显示，别把它变成一个看不懂的「操作」 */
export function actionLabel(code) {
  return ACTION_LABELS.find((a) => a.value === code)?.label || code || '操作'
}

/* 动作用颜色分组，扫一眼就知道是哪一类 */
export function actionTone(code) {
  if (!code) return 'tone-other'
  if (code === 'AUTH_LOGIN_FAIL' || code === 'AUTH_LOGIN_LOCK') return 'tone-bad'
  if (code === 'AUTH_LOGIN') return 'tone-ok'
  if (code.startsWith('RECORD')) return 'tone-record'
  if (code.startsWith('CONTACT')) return 'tone-contact'
  if (code.startsWith('USER')) return 'tone-user'
  if (code === 'BACKUP_DOWNLOAD') return 'tone-backup'
  return 'tone-other'
}

/* 空列表分两种：本来就没有日志，还是筛选没命中。文案要分开，不然筛到空会以为日志被清了 */
export function hasLogFilter(query = {}, dateRange = []) {
  return !!(String(query.keyword || '').trim() || query.action || (dateRange && dateRange.length))
}

/* 后端返回 ISO 风格字符串，兼容 "2026-12-25T09:30:00" 与 "2026-12-25 09:30:00" */
export function parseLogTime(text) {
  if (!text) return null
  const d = new Date(String(text).replace(' ', 'T'))
  return Number.isNaN(d.getTime()) ? null : d
}

const pad = (n) => String(n).padStart(2, '0')

export function logDateText(text) {
  const d = parseLogTime(text)
  if (!d) return text || ''
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
}

export function logTimeText(text) {
  const d = parseLogTime(text)
  if (!d) return ''
  return `${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`
}

/* 手机端说明整段被收掉，条数与「不进备份」挪到标签右侧一行 */
export function logTabMeta(total, type = 'biz') {
  const parts = []
  if (total) parts.push(`共 ${total} 条`)
  if (type === 'auth') parts.push('不进备份')
  return parts.join(' · ')
}

/* 空列表提示语：筛过与没筛过说得不是一回事 */
export function logEmptyText(query = {}, dateRange = [], type = 'biz') {
  const auth = type === 'auth'
  if (hasLogFilter(query, dateRange)) {
    return auth
      ? '没有符合条件的登录记录，换个条件试试'
      : '没有符合条件的记录，换个条件试试'
  }
  return auth
    ? '还没有登录记录，有人登录后就会记一笔'
    : '还没有操作记录，从现在起每一步都会留痕'
}
