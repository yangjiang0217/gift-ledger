import { createRouter, createWebHistory, createWebHashHistory } from 'vue-router'

const routes = [
  { path: '/login', name: 'Login', component: () => import('../views/Login.vue') },
  {
    path: '/',
    component: () => import('../views/Layout.vue'),
    redirect: '/records',
    children: [
      { path: 'records', name: 'Records', component: () => import('../views/Records.vue') },
      { path: 'contacts', name: 'Contacts', component: () => import('../views/Contacts.vue') },
      { path: 'stats', name: 'Stats', component: () => import('../views/Stats.vue') },
      { path: 'users', name: 'Users', component: () => import('../views/Users.vue') },
      { path: 'me', name: 'Me', component: () => import('../views/MobileMe.vue') }
    ]
  }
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
  if (to.path !== '/login' && !token) return '/login'
  if (to.path === '/login' && token) return '/'
  return true
})

export default router
