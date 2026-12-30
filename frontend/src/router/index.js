import { createRouter, createWebHistory, createWebHashHistory } from 'vue-router'

const routes = [
  { path: '/login', name: 'Login', component: () => import('../views/Login.vue'), meta: { title: '登录' } },
  {
    path: '/',
    component: () => import('../views/Layout.vue'),
    redirect: '/stats',
    children: [
      { path: 'records', name: 'Records', component: () => import('../views/Records.vue'), meta: { title: '往来记录' } },
      /* 借还和人情是两套账，各占一个页面 */
      { path: 'debts', name: 'Debts', component: () => import('../views/Debts.vue'), meta: { title: '借还' } },
      { path: 'contacts', name: 'Contacts', component: () => import('../views/Contacts.vue'), meta: { title: '往来对象' } },
      { path: 'stats', name: 'Stats', component: () => import('../views/Stats.vue'), meta: { title: '人情概览' } },
      { path: 'users', name: 'Users', component: () => import('../views/Users.vue'), meta: { title: '用户管理' } },
      { path: 'logs', name: 'Logs', component: () => import('../views/Logs.vue'), meta: { title: '操作日志' } },
      { path: 'me', name: 'Me', component: () => import('../views/MobileMe.vue'), meta: { title: '我的' } }
    ]
  },
  /* 地址栏敲错或不认识的老链接别留一片空白，直接回首页 */
  { path: '/:pathMatch(.*)*', redirect: '/' }
]

// 同源部署（nginx 托管）用 history 模式，由 try_files 兜底；
// 前后端分离、演示构建或静态托管到不支持重写的 CDN 时，用 hash 模式避免刷新 404
const useHash = import.meta.env.VITE_API_BASE || import.meta.env.VITE_DEMO === '1'
const history = useHash ? createWebHashHistory() : createWebHistory()

const router = createRouter({
  history,
  routes
})

router.beforeEach((to) => {
  const token = localStorage.getItem('token')
  if (to.path !== '/login' && !token) {
    // 把原目标带上，登录后回到这一页：从对象页点进往来、收藏或分享出去的链接都不会丢
    return to.fullPath === '/' ? '/login' : { path: '/login', query: { redirect: to.fullPath } }
  }
  if (to.path === '/login' && token) return '/'
  // 操作日志与用户管理只有管理员能进，非管理员直接敲地址栏也回主页
  if (to.path === '/logs' || to.path === '/users') {
    const user = JSON.parse(localStorage.getItem('user') || '{}')
    if (user.role !== 'admin') return '/stats'
  }
  return true
})

// 标签标题只做到页面级（菜单粗项），不拼对象名、搜索词这类细内容
// 站内跳转统一走 replace（见各页 router.replace），浏览器历史里不再堆一串同名条目
router.afterEach((to) => {
  document.title = to.meta && to.meta.title ? `${to.meta.title} · 人情账本` : '人情账本'
})

export default router
