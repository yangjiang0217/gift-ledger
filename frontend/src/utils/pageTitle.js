import { ref } from 'vue'

/**
 * 顶栏栏目名的覆盖值。
 *
 * 默认一直用路由 meta.title；有些页面内部还有子标签（比如日志页的「业务操作 / 登录记录」），
 * 顶上却仍写着大栏目名，看起来像没切过去。这类页面在切换子标签时调用 setPageTitle 顶掉，
 * 离开页面时调用 clearPageTitle 还原，避免把覆盖值带到别的页。
 */
export const pageTitleOverride = ref('')

export function setPageTitle(title) {
  pageTitleOverride.value = title || ''
}

export function clearPageTitle() {
  pageTitleOverride.value = ''
}
