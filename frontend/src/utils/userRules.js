/*
 * 账号维护的口径：内置管理员动不得、本人只能去别处改自己的密码、
 * 编辑时姓名与角色没动就不保存。原来都写在 Users.vue 里。
 */

/* 初始化时自带的管理员，后端也拦着不让改角色、不让停用 */
export const BUILTIN_ADMIN = 'admin'

export function isBuiltinUser(row) {
  return !!row && row.username === BUILTIN_ADMIN
}

/* 自己与内置管理员都停用不掉：一个会把自己锁在外面，一个会没人能管 */
export function canToggleUser(row, currentUserId) {
  if (!row) return false
  if (isBuiltinUser(row)) return false
  return String(row.id) !== String(currentUserId)
}

/* 本人改密码要走「改密码」那条路（要填原密码），这里不给重置 */
export function canResetUserPassword(row, currentUserId) {
  if (!row) return false
  return String(row.id) !== String(currentUserId)
}

/* 内置管理员的角色固定在 admin，不给换 */
export function roleLockedFor(form) {
  return !!form && !!form.id && form.username === BUILTIN_ADMIN
}

export function userSnapshot(form = {}) {
  return {
    realName: String(form.realName || '').trim(),
    role: form.role || ''
  }
}

/* 编辑账号：姓名和角色都没动就不保存，按钮置灰、请求也不发 */
export function isUserDirty(form = {}, origin = null) {
  if (!form.id || !origin) return true
  const now = userSnapshot(form)
  return now.realName !== origin.realName || now.role !== origin.role
}

/* 本人改密码的入口按端分开说：手机在「我的」，电脑在右上角账号菜单 */
export function selfPwdHint(isPhone) {
  return isPhone ? '本人改密码请到「我的 → 登录密码」' : '本人改密码点右上角账号 →「改密码」'
}

/* 账号列表里角色文案；未知角色原样显示，别硬翻成「录入」 */
export const ROLE_TEXT = { admin: '管理员', normal: '录入', viewer: '只读' }

export function roleText(role) {
  return ROLE_TEXT[role] || role
}
