<template>
  <div class="me">
    <section class="profile">
      <span class="big-avatar">{{ initial }}</span>
      <div class="who">
        <h2>{{ user.realName || user.username }}</h2>
        <p>
          <span class="chip" :class="role">{{ roleText }}</span>
          <span class="account num">{{ user.username }}</span>
        </p>
      </div>
    </section>

    <section v-if="isAdmin" class="group">
      <button type="button" class="cell" :disabled="backuping" @click="backupNow">
        <span class="cell-main">
          <span class="cell-title">一键备份下载</span>
          <span class="cell-desc">数据库、配置与证书打包成 zip，下载后请妥善保存</span>
        </span>
        <span class="cell-extra">
          <span v-if="backuping" class="loading">打包中…</span>
          <svg v-else viewBox="0 0 24 24" width="17" height="17" fill="none" stroke="currentColor" stroke-width="1.8">
            <path d="M12 4v11m0 0l-4-4m4 4l4-4M5 19h14" stroke-linecap="round" stroke-linejoin="round" />
          </svg>
        </span>
      </button>

      <button type="button" class="cell" @click="router.push('/users')">
        <span class="cell-main">
          <span class="cell-title">用户管理</span>
          <span class="cell-desc">家庭最多 5 个账号，按角色分配权限</span>
        </span>
        <span class="cell-extra arrow">›</span>
      </button>
    </section>

    <section class="group">
      <div class="cell static">
        <span class="cell-main">
          <span class="cell-title">当前版本</span>
        </span>
        <span class="cell-extra num">1.0.0</span>
      </div>
      <div class="cell static">
        <span class="cell-main">
          <span class="cell-title">数据存放</span>
          <span class="cell-desc">演示版数据保存在本机浏览器，清空浏览器数据即恢复初始示例</span>
        </span>
      </div>
    </section>

    <button type="button" class="logout" @click="onLogout">退出登录</button>

    <p class="foot">人情账本 · 家里自己用的小账本</p>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { useBackup } from '../composables/useBackup'

const router = useRouter()
const { backuping, backupNow } = useBackup()

const user = JSON.parse(localStorage.getItem('user') || '{}')
const role = user.role || ''
const isAdmin = computed(() => role === 'admin')
const roleText = computed(() => ({ admin: '管理员', normal: '录入', viewer: '只读' }[role] || role))
const initial = computed(() => (user.realName || user.username || '?').slice(0, 1))

function onLogout() {
  localStorage.removeItem('token')
  localStorage.removeItem('user')
  router.replace('/login')
}
</script>

<style scoped>
.me {
  max-width: 560px;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.profile {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 18px 16px;
  background: var(--panel);
  border: 1px solid var(--line);
  border-radius: 18px;
  box-shadow: var(--shadow-1);
}

.big-avatar {
  width: 54px;
  height: 54px;
  flex: none;
  border-radius: 50%;
  display: grid;
  place-items: center;
  background: linear-gradient(160deg, #eef5f2, #e0ebe6);
  color: var(--brand);
  font-size: 22px;
  font-weight: 700;
}

.who h2 {
  margin: 0 0 4px;
  font-size: 19px;
  font-weight: 650;
  letter-spacing: -0.3px;
}

.who p {
  margin: 0;
  display: flex;
  align-items: center;
  gap: 8px;
}

.chip {
  display: inline-block;
  padding: 1px 8px;
  border-radius: 7px;
  font-size: 11.5px;
  font-weight: 550;
  background: #f4f2fe;
  color: #7d76a6;
}

.chip.admin {
  background: var(--accent-soft);
  color: var(--accent);
}

.chip.normal {
  background: var(--brand-soft);
  color: var(--brand);
}

.chip.viewer {
  background: #eef1f5;
  color: #5f6f84;
}

.account {
  font-size: 12.5px;
  color: var(--ink-3);
}

.group {
  background: var(--panel);
  border: 1px solid var(--line);
  border-radius: 18px;
  box-shadow: var(--shadow-1);
  overflow: hidden;
}

.cell {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 14px 16px;
  border: none;
  border-bottom: 1px solid var(--line-2);
  background: none;
  font-family: inherit;
  text-align: left;
  cursor: pointer;
}

.cell:last-child {
  border-bottom: none;
}

.cell.static {
  cursor: default;
}

.cell:active:not(.static):not(:disabled) {
  background: #faf8f4;
}

.cell:disabled {
  cursor: default;
}

.cell-main {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.cell-title {
  font-size: 14.5px;
  font-weight: 550;
  color: var(--ink);
}

.cell-desc {
  font-size: 12px;
  color: var(--ink-3);
  line-height: 1.6;
}

.cell-extra {
  margin-left: auto;
  display: flex;
  align-items: center;
  color: var(--ink-3);
  font-size: 13px;
  flex: none;
}

.cell-extra.arrow {
  font-size: 20px;
  line-height: 1;
}

.loading {
  font-size: 12.5px;
  color: var(--brand);
}

.logout {
  margin-top: 2px;
  padding: 14px;
  border: 1px solid var(--line);
  border-radius: 16px;
  background: var(--panel);
  color: #b23b3b;
  font-family: inherit;
  font-size: 14.5px;
  font-weight: 550;
  cursor: pointer;
}

.logout:active {
  background: #fdf3f3;
}

.foot {
  margin: 6px 0 0;
  text-align: center;
  font-size: 11.5px;
  color: var(--ink-3);
}

/* 手机上更像 App：卡片只留底色，不要描边 */
@media (max-width: 768px) {
  .profile,
  .group,
  .logout {
    border: none;
    box-shadow: none;
  }
  .logout {
    background: #fff;
  }
}
</style>
