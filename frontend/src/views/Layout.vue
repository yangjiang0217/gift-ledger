<template>
  <!-- 桌面端：网页形态 -->
  <div v-if="!isMobile" class="shell">
    <aside class="side">
      <div class="brand">
        <span class="mark"></span>
        <span class="name">人情账本</span>
      </div>

      <nav class="nav">
        <router-link
          v-for="item in menus"
          :key="item.path"
          :to="item.path"
          class="nav-item"
          :class="{ active: activeMenu === item.path }"
        >
          <span class="glyph" v-html="item.icon"></span>
          <span class="label">{{ item.label }}</span>
        </router-link>
      </nav>

      <div class="side-foot">
        <span class="dot"></span>
        <span>家庭共享 · 最多 5 人</span>
      </div>
    </aside>

    <div class="body">
      <header class="top">
        <div class="who">
          <span class="avatar">{{ initial }}</span>
          <span class="meta">
            <span class="nick">{{ user.realName || user.username }}</span>
            <span class="role" :class="role">{{ roleText }}</span>
          </span>
        </div>
        <div class="ops">
          <el-button v-if="isAdmin" :loading="backuping" class="backup-btn" @click="backupNow">
            一键备份下载
          </el-button>
          <el-button text @click="onLogout">退出登录</el-button>
        </div>
      </header>

      <main class="content">
        <router-view />
      </main>
    </div>
  </div>

  <!-- 手机端：App 形态（顶栏 + 底部 Tab） -->
  <div v-else class="app">
    <header class="appbar">
      <button v-if="!isTabPage" type="button" class="back" @click="goBack">
        <svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2">
          <path d="M15 5l-7 7 7 7" stroke-linecap="round" stroke-linejoin="round" />
        </svg>
        <span>{{ parentLabel }}</span>
      </button>
      <span v-else class="app-brand">
        <span class="mark"></span>
        人情账本
      </span>
      <button type="button" class="me-btn" @click="router.push('/me')">
        <span class="avatar-sm">{{ initial }}</span>
      </button>
    </header>

    <main class="app-main">
      <router-view />
    </main>

    <nav class="tabbar">
      <button
        v-for="t in tabs"
        :key="t.path"
        type="button"
        class="tab"
        :class="{ active: isActive(t) }"
        @click="router.push(t.path)"
      >
        <span class="ico" v-html="t.icon"></span>
        <span class="tlabel">{{ t.label }}</span>
      </button>
    </nav>
  </div>
</template>

<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useBackup } from '../composables/useBackup'

const route = useRoute()
const router = useRouter()
const { backuping, backupNow } = useBackup()

const user = JSON.parse(localStorage.getItem('user') || '{}')
const role = user.role || ''
const isAdmin = computed(() => role === 'admin')
const roleText = computed(() => ({ admin: '管理员', normal: '录入', viewer: '只读' }[role] || role))
const activeMenu = computed(() => route.path)
const initial = computed(() => (user.realName || user.username || '?').slice(0, 1))

/* 手机与电脑用两套外壳，靠视口宽度切换，只渲染其中一套 */
const mq = window.matchMedia('(max-width: 768px)')
const isMobile = ref(mq.matches)
const onChange = (e) => {
  isMobile.value = e.matches
}
onMounted(() => mq.addEventListener('change', onChange))
onUnmounted(() => mq.removeEventListener('change', onChange))

const iconRecords =
  '<svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="1.7"><path d="M4 6h16M4 12h16M4 18h10"/></svg>'
const iconContacts =
  '<svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="1.7"><circle cx="9" cy="8" r="3"/><path d="M3.5 19c0-3 2.5-5 5.5-5s5.5 2 5.5 5"/><path d="M16 6.5a2.6 2.6 0 0 1 0 5M17 14c2.2.4 3.5 2.2 3.5 4.5"/></svg>'
const iconStats =
  '<svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="1.7"><path d="M5 19V9M12 19V5M19 19v-6"/></svg>'
const iconMe =
  '<svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="1.7"><circle cx="12" cy="8" r="3.4"/><path d="M4.8 20c0-3.4 3.2-5.6 7.2-5.6s7.2 2.2 7.2 5.6"/></svg>'

const menus = computed(() => {
  const list = [
    { path: '/records', label: '往来记录', icon: iconRecords },
    { path: '/contacts', label: '往来对象', icon: iconContacts },
    { path: '/stats', label: '统计汇总', icon: iconStats }
  ]
  if (isAdmin.value) {
    list.push({
      path: '/users',
      label: '用户管理',
      icon: '<svg viewBox="0 0 24 24" width="17" height="17" fill="none" stroke="currentColor" stroke-width="1.7"><circle cx="12" cy="7" r="3.2"/><path d="M5 20c0-3.6 3.1-6 7-6s7 2.4 7 6"/></svg>'
    })
  }
  return list
})

/* App 底部导航：用户管理收进“我的” */
const tabs = [
  { path: '/records', label: '记录', icon: iconRecords },
  { path: '/contacts', label: '对象', icon: iconContacts },
  { path: '/stats', label: '统计', icon: iconStats },
  { path: '/me', label: '我的', icon: iconMe }
]

const isTabPage = computed(() => tabs.some((t) => t.path === route.path))

function isActive(tab) {
  if (tab.path === '/me') return route.path === '/me' || route.path === '/users'
  return route.path === tab.path
}

const parentLabel = computed(() => (route.path === '/users' ? '我的' : '返回'))

function goBack() {
  if (window.history.length > 1) router.back()
  else router.replace('/me')
}

function onLogout() {
  localStorage.removeItem('token')
  localStorage.removeItem('user')
  router.replace('/login')
}
</script>

<style scoped>
/* ========== 桌面网页外壳 ========== */
.shell {
  display: flex;
  min-height: 100vh;
  background: var(--bg);
}

.side {
  width: 208px;
  flex: 0 0 208px;
  display: flex;
  flex-direction: column;
  gap: 18px;
  padding: 20px 14px;
  background: #fffdfa;
  border-right: 1px solid var(--line);
}

.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 4px 8px 14px;
}

.mark {
  position: relative;
  width: 20px;
  height: 20px;
  border-radius: 6px;
  background: var(--brand);
}

.mark::after {
  content: '';
  position: absolute;
  right: -3px;
  bottom: -3px;
  width: 9px;
  height: 9px;
  border-radius: 3px;
  background: var(--accent);
  border: 2px solid #fffdfa;
}

.brand .name {
  font-size: 15.5px;
  font-weight: 700;
  letter-spacing: -0.2px;
}

.nav {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.nav-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  border-radius: var(--radius-sm);
  color: var(--ink-2);
  text-decoration: none;
  font-size: 14px;
  transition: background 0.16s, color 0.16s;
}

.nav-item:hover {
  background: #f5f2ec;
  color: var(--ink);
}

.nav-item.active {
  background: var(--brand-soft);
  color: var(--brand);
  font-weight: 600;
}

.nav-item .glyph {
  display: flex;
  color: currentColor;
  opacity: 0.85;
}

.side-foot {
  margin-top: auto;
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 10px 8px 2px;
  font-size: 11.5px;
  color: var(--ink-3);
}

.side-foot .dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #7fb3a1;
}

.body {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
}

.top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 24px;
  background: rgba(255, 253, 250, 0.9);
  backdrop-filter: blur(6px);
  border-bottom: 1px solid var(--line);
  position: sticky;
  top: 0;
  z-index: 10;
}

.who {
  display: flex;
  align-items: center;
  gap: 10px;
}

.avatar {
  width: 32px;
  height: 32px;
  border-radius: 50%;
  display: grid;
  place-items: center;
  background: var(--brand-soft);
  color: var(--brand);
  font-weight: 700;
  font-size: 14px;
}

.meta {
  display: flex;
  flex-direction: column;
  line-height: 1.25;
}

.nick {
  font-size: 13.5px;
  font-weight: 600;
}

.role {
  font-size: 11.5px;
  color: var(--ink-3);
}

.role.admin {
  color: var(--accent);
}

.role.viewer {
  color: #6b7a8f;
}

.ops {
  display: flex;
  align-items: center;
  gap: 8px;
}

.backup-btn {
  --el-button-bg-color: #fff;
  --el-button-border-color: #e3ded5;
  --el-button-text-color: var(--ink-2);
}

.content {
  flex: 1;
  min-width: 0;
  padding: 20px 24px 40px;
  max-width: 1240px;
  width: 100%;
  margin: 0 auto;
}

/* ========== 手机 App 外壳 ========== */
.app {
  min-height: 100vh;
  min-height: 100dvh;
  display: flex;
  flex-direction: column;
  background: var(--bg);
}

.appbar {
  position: sticky;
  top: 0;
  z-index: 20;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  height: 50px;
  padding: 0 12px;
  padding-top: env(safe-area-inset-top);
  background: rgba(250, 249, 246, 0.92);
  backdrop-filter: blur(10px);
  border-bottom: 1px solid var(--line-2);
}

.app-brand {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-size: 15px;
  font-weight: 700;
  letter-spacing: -0.2px;
}

.app-brand .mark {
  width: 18px;
  height: 18px;
  border-radius: 5px;
}

.app-brand .mark::after {
  width: 8px;
  height: 8px;
  border-radius: 2.5px;
  border: 2px solid #faf9f6;
}

.back {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  border: none;
  background: none;
  padding: 6px 6px 6px 0;
  color: var(--brand);
  font-size: 14px;
  font-family: inherit;
  cursor: pointer;
}

.me-btn {
  border: none;
  background: none;
  padding: 0;
  cursor: pointer;
}

.avatar-sm {
  width: 30px;
  height: 30px;
  border-radius: 50%;
  display: grid;
  place-items: center;
  background: var(--brand-soft);
  color: var(--brand);
  font-weight: 700;
  font-size: 13px;
}

.app-main {
  flex: 1;
  min-width: 0;
  padding: 12px 12px calc(74px + env(safe-area-inset-bottom));
}

.tabbar {
  position: fixed;
  left: 0;
  right: 0;
  bottom: 0;
  z-index: 30;
  display: flex;
  align-items: stretch;
  gap: 2px;
  padding: 6px 6px calc(6px + env(safe-area-inset-bottom));
  background: rgba(255, 254, 252, 0.96);
  backdrop-filter: blur(12px);
  border-top: 1px solid var(--line-2);
}

.tab {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 2px;
  padding: 6px 0 4px;
  border: none;
  background: none;
  border-radius: 12px;
  color: var(--ink-3);
  font-family: inherit;
  cursor: pointer;
  transition: color 0.16s;
}

.tab .ico {
  display: flex;
}

.tab .tlabel {
  font-size: 10.5px;
  letter-spacing: 0.2px;
}

.tab.active {
  color: var(--brand);
}

.tab.active .tlabel {
  font-weight: 600;
}

.tab:active {
  background: rgba(31, 111, 92, 0.06);
}
</style>
