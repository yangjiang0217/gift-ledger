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
          replace
          class="nav-item"
          :class="{ active: activeMenu === item.path }"
        >
          <span class="glyph" v-html="item.icon"></span>
          <span class="label">{{ item.label }}</span>
        </router-link>
      </nav>

      <div class="side-foot">
        <span class="dot"></span>
        <span>家庭共享</span>
      </div>
    </aside>

    <div class="body">
      <header class="top">
        <div class="top-inner">
          <!-- 当前栏目名放在顶栏左边，和右边那组操作凑成一行，不再是一条左空右满的带子 -->
          <h1 class="top-title">{{ pageTitle }}</h1>
          <div class="ops">
            <el-button v-if="canWrite" type="primary" class="quick-add" @click="openQuickRecord">
              ＋ 记一笔
            </el-button>
            <el-button v-if="isAdmin" :loading="backuping" class="backup-btn" @click="backupNow">
              一键备份下载
            </el-button>
            <!-- 账号信息按常规做法收到右上角，点开是角色、账号和退出 -->
            <el-dropdown trigger="click" placement="bottom-end" @command="onUserMenu">
              <button type="button" class="who" :title="user.realName || user.username">
                <span class="avatar" :class="avatarIsImage ? '' : avatarPreset">
                  <img v-if="avatarIsImage" :src="avatar" alt="" />
                  <template v-else>{{ initial }}</template>
                </span>
                <span class="nick">{{ user.realName || user.username }}</span>
                <span class="caret" aria-hidden="true">▾</span>
              </button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item disabled>{{ roleLabel }} · {{ user.username }}</el-dropdown-item>
                  <!-- 自己改密码的入口：电脑端没有「我的」那一页，放在账号菜单里 -->
                  <el-dropdown-item command="password" divided>改密码</el-dropdown-item>
                  <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </div>
        </div>
      </header>

      <main class="content">
        <div class="content-inner">
          <router-view v-slot="{ Component }">
            <transition name="page" mode="out-in">
              <component :is="Component" />
            </transition>
          </router-view>
        </div>
      </main>
    </div>
  </div>

  <!-- 手机端：App 形态（顶栏 + 底部 Tab） -->
  <div v-else class="app">
    <header class="appbar">
      <button v-if="!isTabPage" type="button" class="back" @click="goBack">
        <svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" stroke-width="2">
          <path d="M15 5l-7 7 7 7" stroke-linecap="round" stroke-linejoin="round" />
        </svg>
        <span>{{ parentLabel }}</span>
      </button>
      <span v-else class="app-brand">
        <span class="mark"></span>
        人情账本
      </span>
      <button type="button" class="me-btn" @click="router.replace('/me')">
        <span class="avatar-sm" :class="avatarIsImage ? '' : avatarPreset">
          <img v-if="avatarIsImage" :src="avatar" alt="" />
          <template v-else>{{ initial }}</template>
        </span>
      </button>
    </header>

    <main class="app-main" :class="{ 'no-scroll': fillPage }">
      <router-view v-slot="{ Component }">
        <transition name="page" mode="out-in">
          <component :is="Component" />
        </transition>
      </router-view>
    </main>

    <nav class="tabbar" :class="{ 'no-add': !canWrite }">
      <button
        v-for="t in tabsLeft"
        :key="t.path"
        type="button"
        class="tab"
        :class="{ active: isActive(t) }"
        @click="router.replace(t.path)"
      >
        <span class="ico" v-html="t.icon"></span>
        <span class="tlabel">{{ t.label }}</span>
      </button>
      <button v-if="canWrite" type="button" class="tab-add" aria-label="记一笔" @click="openQuickRecord">
        <span class="bump" aria-hidden="true"></span>
        <span class="plus">
          <svg viewBox="0 0 24 24" width="26" height="26" fill="none" stroke="currentColor" stroke-width="2.4">
            <path d="M12 5v14M5 12h14" stroke-linecap="round" />
          </svg>
        </span>
      </button>
      <button
        v-for="t in tabsRight"
        :key="t.path"
        type="button"
        class="tab"
        :class="{ active: isActive(t) }"
        @click="router.replace(t.path)"
      >
        <span class="ico" v-html="t.icon"></span>
        <span class="tlabel">{{ t.label }}</span>
      </button>
    </nav>
  </div>

  <!-- 随时可记账：两个外壳共用同一个弹窗 -->
  <RecordDialog
    v-if="quickRecordOpen"
    v-model="quickRecordOpen"
    :default-kind="quickKind"
    @saved="onQuickSaved"
  />

  <!-- 自己改密码：电脑端从右上角账号菜单进 -->
  <ChangePasswordDialog v-model="pwdVisible" />
</template>

<script setup>
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useBackup } from '../composables/useBackup'
import { getCurrentUser, keepAlive } from '../api/auth'
import RecordDialog from '../components/RecordDialog.vue'
import ChangePasswordDialog from '../components/ChangePasswordDialog.vue'
import { pageTitleOverride } from '../utils/pageTitle'
/* 登录人是谁、能干什么、头像怎么画、底栏哪个亮点：口径都在 utils/profile.js */
import {
  isAdminRole,
  canWriteRole,
  initialOf,
  avatarIsImage as avatarIsImageFn,
  avatarPresetOf,
  tabActive,
  isTabPagePath,
  isFillPagePath,
  defaultRecordKind,
  splitTabs
} from '../utils/profile'
/* 角色文案与用户管理页共用一份，别在这里另抄一张表 */
import { roleText } from '../utils/userRules'

const route = useRoute()
const router = useRouter()
const { backuping, backupNow } = useBackup()

/* 头像与姓名可能在「我的」里改过，用响应式的一份，改完立刻更新 */
const user = ref(JSON.parse(localStorage.getItem('user') || '{}'))
const role = computed(() => user.value.role || '')
const isAdmin = computed(() => isAdminRole(role.value))
/* 只读（viewer）只能看：不出现记账入口 */
const canWrite = computed(() => canWriteRole(role.value))
/* 模板里用的是 roleLabel，别和 utils 里同名的 roleText 搅在一起 */
const roleLabel = computed(() => roleText(role.value))
const activeMenu = computed(() => route.path)
/* 顶栏左侧的栏目名：与各页正文里原来那行大标题同字，正文里就不再重复 */
/* 页面内部有子标签时（日志页）会覆盖成当前子标签名，离开页面自动清掉 */
const pageTitle = computed(() => pageTitleOverride.value || route.meta.title || '')
const initial = computed(() => initialOf(user.value))
const avatar = computed(() => user.value.avatar || '')
const PRESETS = ['g1', 'g2', 'g3', 'g4', 'g5', 'g6', 'g7', 'g8']
const avatarIsImage = computed(() => avatarIsImageFn(avatar.value))
const avatarPreset = computed(() => avatarPresetOf(avatar.value, PRESETS))

function syncUser() {
  user.value = JSON.parse(localStorage.getItem('user') || '{}')
}

/* 手机与电脑用两套外壳，靠视口宽度切换，只渲染其中一套 */
const mq = window.matchMedia('(max-width: 768px)')
const isMobile = ref(mq.matches)
const onChange = (e) => {
  isMobile.value = e.matches
}
onMounted(() => {
  mq.addEventListener('change', onChange)
  window.addEventListener('gift:profile-changed', syncUser)
  syncViewportHeight()
  window.addEventListener('resize', syncViewportHeight)
  window.addEventListener('orientationchange', syncViewportHeight)
  window.visualViewport?.addEventListener('resize', syncViewportHeight)
  refreshProfile()
  startHeartbeat()
})

/* 手机外壳的高度：老内核不认 100dvh，退回的 100vh 按“地址栏收起”算，页面会比实际可视区高一截，
   底栏固定的同时把最后一条和分页推到屏幕外。用真实可视高度顶掉它；打字时（输入法弹出）不跟着缩，
   免得列表和分页每敲一个字就跳一下。 */
function syncViewportHeight() {
  const el = document.activeElement
  if (el && (el.tagName === 'INPUT' || el.tagName === 'TEXTAREA' || el.isContentEditable)) return
  const h = Math.round(window.visualViewport?.height || window.innerHeight)
  document.documentElement.style.setProperty('--app-h', `${h}px`)
}

/* 保活：页面可见时每 3 分钟顺延一次 10 分钟的短窗口，对账那种长时间不动鼠标的活也不会中途掉线。
   标签页在后台就停掉，切回前台立刻补一次；短窗口已经过期会被统一拦截引导重登，不会等你填完一屏才踢。
   注意：保活只顺延短窗口，4 小时长窗口仍只认真实业务操作。 */
const HEARTBEAT_MS = 3 * 60 * 1000
let heartbeatTimer = null

async function heartbeat() {
  if (!localStorage.getItem('token')) return
  try {
    await keepAlive()
  } catch (e) {
    // 401 由 request 拦截器统一踢回登录页；网络抖动不打扰用户
  }
}

function onVisibilityChange() {
  if (document.visibilityState === 'visible') heartbeat()
}

function startHeartbeat() {
  stopHeartbeat()
  heartbeatTimer = setInterval(() => {
    if (document.visibilityState === 'visible') heartbeat()
  }, HEARTBEAT_MS)
  document.addEventListener('visibilitychange', onVisibilityChange)
}

function stopHeartbeat() {
  if (heartbeatTimer) {
    clearInterval(heartbeatTimer)
    heartbeatTimer = null
  }
  document.removeEventListener('visibilitychange', onVisibilityChange)
}

/* 每次进入应用都向服务端要一次最新资料：
   头像/姓名改了立刻可见，账号被停用也会在下次进入时被拦下 */
async function refreshProfile() {
  if (!localStorage.getItem('token')) return
  try {
    const me = await getCurrentUser()
    if (me && me.userId) {
      const next = { ...JSON.parse(localStorage.getItem('user') || '{}'), ...me }
      localStorage.setItem('user', JSON.stringify(next))
      syncUser()
    }
  } catch (e) {
    // 401/403 由 request 拦截器统一跳登录，这里不再弹错
  }
}
onUnmounted(() => {
  mq.removeEventListener('change', onChange)
  window.removeEventListener('gift:profile-changed', syncUser)
  window.removeEventListener('resize', syncViewportHeight)
  window.removeEventListener('orientationchange', syncViewportHeight)
  window.visualViewport?.removeEventListener('resize', syncViewportHeight)
  stopHeartbeat()
})

/* 手机外壳下锁住页面本身，滚动只发生在内容区 */
watch(
  isMobile,
  (v) => document.body.classList.toggle('app-shell', v),
  { immediate: true }
)
onUnmounted(() => document.body.classList.remove('app-shell'))

const iconRecords =
  '<svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="1.7"><path d="M4 6h16M4 12h16M4 18h10"/></svg>'
const iconContacts =
  '<svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="1.7"><circle cx="9" cy="8" r="3"/><path d="M3.5 19c0-3 2.5-5 5.5-5s5.5 2 5.5 5"/><path d="M16 6.5a2.6 2.6 0 0 1 0 5M17 14c2.2.4 3.5 2.2 3.5 4.5"/></svg>'
const iconDebts =
  '<svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="1.7"><rect x="3" y="6" width="18" height="12" rx="2.4"/><path d="M7 12h4M15 10.5l2 1.5-2 1.5"/></svg>'
const iconStats =
  '<svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="1.7"><path d="M5 19V9M12 19V5M19 19v-6"/></svg>'
const iconMe =
  '<svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="1.7"><circle cx="12" cy="8" r="3.4"/><path d="M4.8 20c0-3.4 3.2-5.6 7.2-5.6s7.2 2.2 7.2 5.6"/></svg>'

const menus = computed(() => {
  // 打开先看家底，统计放第一位当主页
  const list = [
    { path: '/stats', label: '统计汇总', icon: iconStats },
    { path: '/records', label: '往来记录', icon: iconRecords },
    { path: '/debts', label: '借还', icon: iconDebts },
    { path: '/contacts', label: '往来对象', icon: iconContacts }
  ]
  if (isAdmin.value) {
    list.push({
      path: '/users',
      label: '用户管理',
      icon: '<svg viewBox="0 0 24 24" width="17" height="17" fill="none" stroke="currentColor" stroke-width="1.7"><circle cx="12" cy="7" r="3.2"/><path d="M5 20c0-3.6 3.1-6 7-6s7 2.4 7 6"/></svg>'
    })
    list.push({
      path: '/logs',
      label: '操作日志',
      icon: '<svg viewBox="0 0 24 24" width="17" height="17" fill="none" stroke="currentColor" stroke-width="1.7"><rect x="5" y="4" width="14" height="16" rx="2.4"/><path d="M8.5 9h7M8.5 12.5h7M8.5 16h4"/></svg>'
    })
  }
  return list
})

/* App 底部导航：用户管理收进“我的”；这里只列路线，二级页的归属见 utils/profile.js */
const TAB_PATHS = ['/stats', '/records', '/contacts', '/me']
const tabs = [
  { path: '/stats', label: '概览', icon: iconStats },
  { path: '/records', label: '记录', icon: iconRecords },
  { path: '/contacts', label: '对象', icon: iconContacts },
  { path: '/me', label: '我的', icon: iconMe }
]

/* 记账按钮占底栏正中，左右各一半 Tab，两边才对称 */
const { left: tabsLeft, right: tabsRight } = splitTabs(tabs)

/* 在借还页点「记一笔」，弹窗直接停在借还那一档，不用再点一次切换 */
const quickKind = computed(() => defaultRecordKind(route.path))

/* 中间那个凸起的记账按钮：任何页面都能直接开记，不用先跳记录页 */
const quickRecordOpen = ref(false)

function openQuickRecord() {
  if (!canWrite.value) {
    return
  }
  quickRecordOpen.value = true
}

function onQuickSaved() {
  window.dispatchEvent(new Event('gift:records-changed'))
}

/* 顶栏跟人情往来一个样：借还算「记录」这一格的下层，不挂返回 */
const isTabPage = computed(() => isTabPagePath(route.path, TAB_PATHS))

/* 列表页自己内部滚动，页面本身不滚 */
const fillPage = computed(() => isFillPagePath(route.path))

function isActive(tab) {
  return tabActive(route.path, tab.path)
}

/* 二级页顶栏写当前这一页的名字，别再写父页名：从「我的」点进用户管理时，
   顶上却写着「我的」、正文写着「用户管理」，看着像走错了地方 */
const parentLabel = computed(() => route.meta.title || '返回')

/* 二级页（用户管理、操作日志）的返回：站内导航全走 replace，历史里不再压站内条目，
   这里再用 router.back() 会直接退出账本，所以显式回它们共同的上一级「我的」 */
function goBack() {
  router.replace('/me')
}

function onLogout() {
  localStorage.removeItem('token')
  localStorage.removeItem('user')
  router.replace('/login')
}

/* 右上角头像菜单：改密码 / 退出登录 */
const pwdVisible = ref(false)

function onUserMenu(cmd) {
  if (cmd === 'logout') onLogout()
  if (cmd === 'password') pwdVisible.value = true
}
</script>

<style scoped>
/* ========== 桌面网页外壳 ========== */
.shell {
  display: flex;
  height: 100vh;
  height: 100dvh;
  overflow: hidden;
  background: var(--bg);
}

.side {
  width: 212px;
  flex: 0 0 212px;
  height: 100%;
  overflow-y: auto;
  overscroll-behavior: contain;
  display: flex;
  flex-direction: column;
  gap: 18px;
  padding: 20px 14px;
  background: linear-gradient(180deg, #ffffff, #f4f1fe);
  border-right: 1px solid rgba(234, 230, 223, 0.9);
}

.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 4px 8px 14px;
}

.mark {
  position: relative;
  width: 22px;
  height: 22px;
  border-radius: 7.5px;
  background: var(--grad-brand);
  box-shadow: 0 6px 14px -8px rgba(108, 92, 231, 0.7);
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
  border: 2px solid #fdfcff;
}

.brand .name {
  font-size: 16.5px;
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

.nav-item {
  position: relative;
}

.nav-item.active {
  background: var(--grad-brand);
  color: #fff;
  font-weight: 600;
  box-shadow: var(--glow-brand);
}

.nav-item.active .glyph {
  opacity: 1;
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
  min-height: 0;
  height: 100%;
  display: flex;
  flex-direction: column;
}

/* 顶栏在 body 里就不动了，滚动只发生在下面的内容区。
   左边是当前栏目名、右边是全局操作，一行左右分开，不再是一条左空右满的带子；
   也不再画白底和分隔线，跟下面的内容融成一片 */
.top {
  position: relative;
  flex: 0 0 auto;
  padding: 12px 0 0;
  background: transparent;
  z-index: 10;
}

.top-inner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  width: 100%;
  /* 跟下面 .content-inner 用同一套内边距和最大宽度，标题与按钮正好压在内容列的左右边缘上 */
  max-width: 1240px;
  margin: 0 auto;
  padding: 0 24px;
  min-height: 32px;
  box-sizing: border-box;
}

.top-title {
  margin: 0;
  font-size: 19px;
  font-weight: 650;
  letter-spacing: -0.2px;
  color: var(--ink);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

/* 内容从顶栏底下滚过时淡出，不留一道硬切口 */
.top::after {
  content: '';
  position: absolute;
  left: 0;
  right: 0;
  top: 100%;
  height: 10px;
  background: linear-gradient(to bottom, rgba(247, 246, 253, 0.9), rgba(247, 246, 253, 0));
  pointer-events: none;
  z-index: 1;
}

.who {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  max-width: 220px;
  padding: 3px 9px 3px 3px;
  border: 1px solid transparent;
  border-radius: 999px;
  background: transparent;
  font: inherit;
  color: inherit;
  cursor: pointer;
}

.who:hover {
  background: #f6f4ff;
  border-color: var(--line);
}

.who .avatar {
  flex: none;
}

.who .caret {
  flex: none;
  font-size: 10px;
  color: var(--ink-3);
  transform: translateY(1px);
}

.who .meta {
  min-width: 0;
}

.nick {
  font-size: 13.5px;
  font-weight: 600;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.avatar img,
.avatar-sm img {
  width: 100%;
  height: 100%;
  border-radius: 50%;
  object-fit: cover;
  display: block;
}

/* 预置头像：不同渐变底，白字首字 */
.avatar.g1,
.avatar-sm.g1 { background: linear-gradient(135deg, #7b5cff, #2ee6c8); }
.avatar.g2,
.avatar-sm.g2 { background: linear-gradient(135deg, #ff6b9d, #ffa45c); }
.avatar.g3,
.avatar-sm.g3 { background: linear-gradient(135deg, #4a8cff, #7bd6ff); }
.avatar.g4,
.avatar-sm.g4 { background: linear-gradient(135deg, #ffb03a, #ff6b6b); }
.avatar.g5,
.avatar-sm.g5 { background: linear-gradient(135deg, #35c76a, #a8e063); }
.avatar.g6,
.avatar-sm.g6 { background: linear-gradient(135deg, #9b5de5, #f15bb5); }
.avatar.g7,
.avatar-sm.g7 { background: linear-gradient(135deg, #00b8d9, #5b8def); }
.avatar.g8,
.avatar-sm.g8 { background: linear-gradient(135deg, #6c5ce7, #ff9ff3); }

.avatar {
  width: 34px;
  height: 34px;
  border-radius: 50%;
  display: grid;
  place-items: center;
  background: var(--grad-brand);
  color: #fff;
  font-weight: 700;
  font-size: 14px;
  box-shadow: 0 6px 16px -8px rgba(108, 92, 231, 0.55);
}

.meta {
  display: flex;
  flex-direction: column;
  line-height: 1.25;
}

.nick {
  font-size: 14.5px;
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

/* 窗口窄的时候按钮不挤成两行被裁掉 */
.ops {
  flex: 0 0 auto;
  display: flex;
  align-items: center;
  gap: 8px;
  white-space: nowrap;
}

.ops :deep(.el-button) {
  flex: 0 0 auto;
}

.backup-btn {
  --el-button-bg-color: #fff;
  --el-button-border-color: #e3ded5;
  --el-button-text-color: var(--ink-2);
}

.content {
  flex: 1;
  min-width: 0;
  min-height: 0;
  overflow-y: auto;
  overscroll-behavior: contain;
  /* 电脑端整页滚的页面（统计汇总、用户管理）：滚动条跟列表页一个调子，
     细、浅灰半透明、悬停加深，别用浏览器默认那条灰块。
     这里不能再写 scrollbar-width / scrollbar-color：Chromium 一旦认了这两个标准属性，
     就会丢掉下面的 ::-webkit-scrollbar 自定义，回退成系统滚动条（两端还带上下箭头） */
}

.content::-webkit-scrollbar {
  width: 10px;
  height: 10px;
}

.content::-webkit-scrollbar-track {
  background: transparent;
}

.content::-webkit-scrollbar-thumb {
  background: rgba(144, 147, 153, 0.32);
  border: 3px solid transparent;
  border-radius: 8px;
  background-clip: content-box;
}

.content:hover::-webkit-scrollbar-thumb {
  background: rgba(144, 147, 153, 0.5);
  border: 3px solid transparent;
  background-clip: content-box;
}

.content-inner {
  padding: 16px 24px 40px;
  max-width: 1240px;
  width: 100%;
  margin: 0 auto;
  box-sizing: border-box;
}

/* 电脑端的流水/日志页（借还、往来记录、操作日志）：整页不滚，
   滚动只发生在列表里，页头、汇总、筛选和分页都钉着不动 */
@media (min-width: 769px) {
  .content-inner:has(.fill-list) {
    height: 100%;
    display: flex;
    flex-direction: column;
    padding-bottom: 18px;
  }
}


/* ========== 手机 App 外壳 ========== */
/* --app-h 由 JS 按真实可视高度写入（老内核不认 100dvh，100vh 又偏大），
   这里保留 100dvh 作为脚本没跑起来时的兜底 */
.app {
  height: 100vh;
  height: var(--app-h, 100dvh);
  display: flex;
  flex-direction: column;
  overflow: hidden;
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
  height: 56px;
  padding: 0 14px;
  padding-top: env(safe-area-inset-top);
  background: rgba(252, 250, 255, 0.96);
  border-bottom: 1px solid rgba(234, 230, 223, 0.7);
}

.app-brand {
  display: inline-flex;
  align-items: center;
  gap: 9px;
  font-size: 17px;
  font-weight: 700;
  letter-spacing: -0.2px;
}

.app-brand .mark {
  width: 24px;
  height: 24px;
  border-radius: 8px;
}

.app-brand .mark::after {
  width: 10px;
  height: 10px;
  border-radius: 3.5px;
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
  font-size: 15px;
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
  width: 34px;
  height: 34px;
  border-radius: 50%;
  display: grid;
  place-items: center;
  background: var(--grad-brand);
  color: #fff;
  font-weight: 700;
  font-size: 14.5px;
  box-shadow: 0 6px 14px -8px rgba(108, 92, 231, 0.6);
}

.app-main {
  flex: 1;
  min-width: 0;
  min-height: 0;
  overflow-y: auto;
  overscroll-behavior: contain;
  -webkit-overflow-scrolling: touch;
  scrollbar-width: none;
  padding: 10px 12px calc(96px + env(safe-area-inset-bottom));
}

.app-main.no-scroll {
  overflow: hidden;
  padding-bottom: 0;
}

.app-main::-webkit-scrollbar {
  width: 0;
  height: 0;
}

.appbar {
  flex: none;
}

.tabbar {
  position: fixed;
  left: 12px;
  right: 12px;
  bottom: calc(10px + env(safe-area-inset-bottom));
  z-index: 30;
  display: flex;
  align-items: stretch;
  gap: 2px;
  padding: 5px;
  border-radius: 26px;
  background: rgba(255, 255, 255, 0.97);
  /* 边界不再是一圈硬边：先用递减的白圈化开，再叠一层品牌色柔光 */
  border: 1px solid rgba(255, 255, 255, 0.45);
  box-shadow:
    0 1px 0 rgba(255, 255, 255, 0.9) inset,
    0 0 0 3px rgba(255, 255, 255, 0.3),
    0 0 0 9px rgba(255, 255, 255, 0.1),
    0 18px 42px -16px rgba(30, 22, 80, 0.34);
}

/* 栏体外面一圈会呼吸的淡紫光晕，把底栏和页面背景接起来 */
.tabbar.no-add .tab {
  padding: 9px 0 8px;
}

.tabbar::before {
  content: '';
  position: absolute;
  inset: -16px;
  z-index: -1;
  border-radius: 42px;
  background: radial-gradient(closest-side, rgba(123, 92, 255, 0.16), rgba(123, 92, 255, 0.05) 62%, rgba(123, 92, 255, 0) 100%);
  filter: blur(12px);
  pointer-events: none;
}

.tab {
  position: relative;
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 2px;
  padding: 7px 0 6px;
  border: none;
  background: none;
  border-radius: 21px;
  color: var(--ink-3);
  font-family: inherit;
  cursor: pointer;
  transition: color 0.18s var(--ease-out), background 0.18s var(--ease-out);
}

.tab .ico {
  display: flex;
  transition: transform 0.2s var(--ease-out);
}

.tab.active::before {
  content: '';
  position: absolute;
  top: 3px;
  width: 30px;
  height: 30px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(123, 92, 255, 0.28), rgba(123, 92, 255, 0) 70%);
}

.tab .tlabel {
  font-size: 10.5px;
  letter-spacing: 0.2px;
}

.tab.active {
  color: var(--brand);
  background: linear-gradient(180deg, rgba(123, 92, 255, 0.14), rgba(46, 230, 200, 0.06));
}

.tab.active .ico {
  transform: translateY(-1px) scale(1.05);
}

.tab.active .tlabel {
  font-weight: 650;
}

.tab:active {
  /* 按下就给同一形状的圆角反馈，避免出现方块高亮 */
  background: linear-gradient(180deg, rgba(123, 92, 255, 0.16), rgba(46, 230, 200, 0.08));
  color: var(--brand);
}
/* 中间记账：嵌在底栏里，从栏体中间拱起来，不脱离栏体悬浮 */
.tab-add {
  position: relative;
  flex: none;
  width: 66px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: flex-end;
  gap: 1px;
  /* 原来按钮下面有一行「记账」文字占位，去掉文字后补回同样高度，圆按钮位置保持不变 */
  padding: 0 0 19px;
  border: none;
  background: none;
  font-family: inherit;
  color: var(--brand);
  cursor: pointer;
}

/* 凸台：与按钮同心的圆底座，两者都是圆，只差一圈白边，形状才协调 */
.tab-add .bump {
  position: absolute;
  left: 50%;
  bottom: 1px;
  width: 64px;
  height: 64px;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.97);
  box-shadow:
    0 1px 0 rgba(255, 255, 255, 0.9) inset,
    0 0 0 3px rgba(255, 255, 255, 0.34),
    0 0 8px 2px rgba(255, 255, 255, 0.26);
  transform: translateX(-50%);
  pointer-events: none;
}

.tab-add .plus {
  position: relative;
  z-index: 1;
  display: grid;
  place-items: center;
  width: 44px;
  height: 44px;
  /* 负 margin 在 flex-end 下不会让按钮位移，靠 top 真正把按钮顶出栏外；8px 是压低后的位置，圆顶正好落在栏顶上沿 */
  top: 8px;
  margin-top: -14px;
  border-radius: 50%;
  color: #fff;
  background: var(--grad-brand);
  box-shadow: 0 8px 18px -10px rgba(108, 92, 231, 0.65);
  transition: transform 0.18s var(--ease-out), box-shadow 0.18s var(--ease-out);
}

.tab-add:active .plus {
  transform: scale(0.94);
  box-shadow: 0 4px 10px -8px rgba(108, 92, 231, 0.6);
}
</style>
