/**
 * 编辑弹窗「到底改没改」的比对口径。
 *
 * 抽成纯函数是为了能单测：界面上没改动就该把「保存」置灰、点了也不发请求，
 * 后端同样判等早退；这条规则两边都要有，逻辑本身不该只活在组件里。
 */

/**
 * 取一份参与比较的快照。
 * 空值统一成 ''、首尾空白去掉、金额转成数值串（"700" 与 "700.00" 是同一次金额，
 * 不该算改动），对象 id 转成字符串（下拉可能给数字也可能给字符串）。
 */
export function recordSnapshot(form) {
  return {
    contactId: form.contactId == null ? '' : String(form.contactId),
    recordDate: form.recordDate || '',
    debtSubType: form.debtSubType || '',
    direction: form.direction || '',
    reason: (form.reason || '').trim(),
    giftCategory: (form.giftCategory || '').trim(),
    amount: form.amount == null || form.amount === '' ? '' : String(Number(form.amount)),
    giftContent: (form.giftContent || '').trim(),
    remark: (form.remark || '').trim()
  }
}

/**
 * 有没有真改动：新建（没有 id）一律算改动；编辑时与打开时的快照逐字段比。
 * origin 为空（还没留快照）时按「有改动」处理，宁可让人点一次，也不挡住真改动。
 */
export function isRecordDirty(form, origin) {
  if (!form || !form.id || !origin) return true
  const now = recordSnapshot(form)
  return Object.keys(origin).some((k) => now[k] !== origin[k])
}
