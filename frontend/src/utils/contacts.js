/*
 * 往来对象的口径：下拉框标签、编辑「改没改」的判定、按对象取统计、停用/恢复的确认文案。
 * 这些原来分散在 RecordDialog、Contacts、Stats、Debts 里各写一份，现在只留一份。
 */

/* 下拉框里带上地址：重名的两位要靠地址分开 */
export function contactLabel(c) {
  if (!c) return ''
  const name = c.name || c.contactName || ''
  const addr = c.address || c.contactAddress || ''
  return addr ? `${name} · ${addr}` : name
}

/* 编辑弹窗的快照与「改没改」：姓名、地址、备注都没动就不该留痕 */
export function contactSnapshot(form = {}) {
  return {
    name: String(form.name || '').trim(),
    address: String(form.address || '').trim(),
    remark: String(form.remark || '').trim()
  }
}

export function isContactDirty(form = {}, origin = null) {
  // 新建一律算改动；没有快照（配合异常）按改过处理，别把真改动挡掉
  if (!form.id || !origin) return true
  const now = contactSnapshot(form)
  return (
    now.name !== origin.name ||
    now.address !== origin.address ||
    now.remark !== origin.remark
  )
}

/* 对象页按当前页的对象 id 取往来笔数：contactId → 统计行 */
export function statsMapById(rows = []) {
  const map = {}
  ;(rows || []).forEach((r) => {
    if (r && r.contactId != null) map[r.contactId] = r
  })
  return map
}

/* 对象不物理删除：停用后历史记录照常显示，记账时选不到。确认文案与按钮口径都在这里 */
export function contactTogglePrompt(row = {}, status) {
  const off = status === 0
  const name = row.name || '这个对象'
  return {
    message: off
      ? `确定停用「${name}」吗？停用后记账时选不到它，已有的往来记录仍会正常显示，随时可以恢复启用。`
      : `确定恢复启用「${name}」吗？恢复后记账时可以重新选到它。`,
    title: off ? '停用对象' : '恢复启用',
    options: {
      type: 'warning',
      confirmButtonText: off ? '确定停用' : '确定启用',
      confirmButtonClass: off ? 'el-button--danger' : '',
      cancelButtonText: '取消'
    }
  }
}
