/*
 * 借还页的口径：四类借还、空列表文案、作废行的样式、作废/恢复的确认文案。
 * 借还和人情两套账的字段规则不同，这里只放借还这一侧，别和记录页混在一起。
 */

/* 借还四类：借出/收回算他欠我，借入/偿还算我欠他 */
export const DEBT_TYPES = [
  { value: 'lend', label: '借出', hint: '我借给他', tone: 'in' },
  { value: 'collect', label: '收回', hint: '他还给我', tone: 'in' },
  { value: 'borrow', label: '借入', hint: '他借给我', tone: 'out' },
  { value: 'repay', label: '偿还', hint: '我还给他', tone: 'out' }
]

export function debtLabel(sub) {
  const t = DEBT_TYPES.find((x) => x.value === sub)
  return t ? t.label : '借还'
}

/* 空列表分两种：本来就没记过借还，还是筛选没命中 */
export function debtEmptyText(query = {}) {
  const filtered = !!String(query.keyword || '').trim() || !!query.debtSubType || !!query.contactId
  return filtered
    ? '没有符合条件的借还记录，换个筛选试试'
    : '还没有借还记录，借出/还钱都记一条，余额自己会轧出来 💸'
}

/* 作废的行整行弱化，一眼能看出是废掉的账 */
export function voidRowClass(row) {
  return row && row.status === 0 ? 'row-voided' : ''
}

function whoOf(row = {}) {
  if (row.contactAddress) return `${row.contactName || '未指定对象'}（${row.contactAddress}）`
  return row.contactName || '未指定对象'
}

/* 作废/恢复借还的确认文案：金额要用同一套 money 写法，别一条写 500 一条写 ¥500.00 */
export function debtTogglePrompt(row = {}, status, money) {
  const off = status === 0
  const who = whoOf(row)
  const amount = typeof money === 'function' ? money(row.amount) : row.amount
  const brief = `${who} · ${row.recordDate} · ${debtLabel(row.debtSubType)} ¥${amount}`
  return {
    message: off
      ? `确定作废「${brief}」吗？作废后这笔不再算进余额，记录本身仍留着，随时可以恢复。`
      : `确定恢复「${brief}」吗？`,
    title: off ? '作废借还' : '恢复借还',
    options: {
      type: 'warning',
      confirmButtonText: off ? '确定作废' : '确定恢复',
      // 作废是破坏性动作，确认键给危险色；恢复不是，保持默认
      confirmButtonClass: off ? 'el-button--danger' : '',
      cancelButtonText: '取消'
    }
  }
}

/* 记录的作废/恢复确认文案：与借还分开写，因为要带的是事由而不是借还类型与金额 */
export function recordTogglePrompt(row = {}, status) {
  const off = status === 0
  const who = whoOf(row)
  const brief = `${who} · ${row.recordDate} · ${row.reason || '未填事由'}`
  return {
    message: off
      ? `确定作废「${brief}」这条记录吗？作废后不计入统计、也不会导出，记录本身仍留着，随时可以恢复。`
      : `确定恢复「${brief}」吗？恢复后重新计入统计与导出。`,
    title: off ? '作废记录' : '恢复记录',
    options: {
      type: 'warning',
      confirmButtonText: off ? '确定作废' : '确定恢复',
      confirmButtonClass: off ? 'el-button--danger' : '',
      cancelButtonText: '取消'
    }
  }
}
