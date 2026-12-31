/*
 * 登录人相关的口径：角色文案与权限、头像取什么、顶栏与底栏该亮哪一格。
 * Layout 与 MobileMe 原来各写一份，改一处忘一处就会出现「电脑上藏了、手机上还在」。
 */

export function isAdminRole(role) {
  return role === 'admin'
}

/* 只读账号能看不能改：写入口（记账、编辑、作废、导入）一律藏掉 */
export function canWriteRole(role) {
  return role !== 'viewer'
}

/* 没有姓名就用账号，再没有就一个问号，别让头像空着 */
export function initialOf(user = {}) {
  return (user.realName || user.username || '?').slice(0, 1)
}

export function avatarIsImage(avatar) {
  return String(avatar || '').startsWith('data:image/')
}

/* 头像可能是预置花色（g1…g8），也可能是一张图；只认列表里的花色 */
export function avatarPresetOf(avatar, presets = []) {
  return presets.includes(avatar) ? avatar : ''
}

/* 底栏高亮：用户管理挂在「我的」下，借还挂在「记录」下，都不另开一格 */
export function tabActive(path, tabPath) {
  if (tabPath === '/me') return path === '/me' || path === '/users'
  if (tabPath === '/records') return path === '/records' || path === '/debts'
  return path === tabPath
}

/* 算不算一级页：一级页不挂返回；借还虽然不在底栏里，也算一级 */
export function isTabPagePath(path, tabPaths = []) {
  return tabPaths.includes(path) || path === '/debts'
}

/* 列表页自己内部滚动，页面本身不滚，这类页要撑满高度 */
export const FILL_PAGES = ['/records', '/debts', '/contacts', '/logs']

export function isFillPagePath(path) {
  return FILL_PAGES.includes(path)
}

/* 在借还页点「记一笔」，弹窗直接停在借还那一档，不用再点一次切换 */
export function defaultRecordKind(path) {
  return path === '/debts' ? 'debt' : 'gift'
}

/* 记账按钮占底栏正中，左右各一半 Tab，两边才对称；奇数时左边多一个 */
export function splitTabs(tabs = []) {
  const half = Math.ceil(tabs.length / 2)
  return { left: tabs.slice(0, half), right: tabs.slice(half) }
}
