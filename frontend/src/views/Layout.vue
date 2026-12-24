<template>
  <el-container class="layout">
    <el-aside width="200px" class="aside">
      <div class="logo">人情账本</div>
      <el-menu :default-active="activeMenu" router background-color="#001529" text-color="#fff"
               active-text-color="#409eff">
        <el-menu-item index="/records">往来记录</el-menu-item>
        <el-menu-item index="/contacts">往来对象</el-menu-item>
        <el-menu-item index="/stats">统计汇总</el-menu-item>
        <el-menu-item index="/users" v-if="isAdmin">用户管理</el-menu-item>
      </el-menu>
    </el-aside>
    <el-container>
      <el-header class="header">
        <div class="user-info">
          <span>{{ user.realName || user.username }}</span>
          <el-tag size="small" :type="roleTagType">{{ roleText }}</el-tag>
        </div>
        <div class="actions">
          <el-button v-if="isAdmin" :loading="backuping" type="warning" @click="onBackup">
            一键备份下载
          </el-button>
          <el-button @click="onLogout">退出登录</el-button>
        </div>
      </el-header>
      <el-main>
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup>
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { downloadBackup, saveBlob } from '../api/backup'

const route = useRoute()
const router = useRouter()
const backuping = ref(false)

const user = JSON.parse(localStorage.getItem('user') || '{}')
const role = user.role || ''
const isAdmin = computed(() => role === 'admin')
const roleText = computed(() => ({ admin: '管理员', normal: '录入', viewer: '只读' }[role] || role))
const roleTagType = computed(() => ({ admin: 'danger', normal: 'primary', viewer: 'info' }[role] || 'info'))
const activeMenu = computed(() => route.path)

async function onBackup() {
  backuping.value = true
  try {
    const blob = await downloadBackup()
    const now = new Date()
    const stamp = `${now.getFullYear()}${String(now.getMonth() + 1).padStart(2, '0')}${String(now.getDate()).padStart(2, '0')}_${String(now.getHours()).padStart(2, '0')}${String(now.getMinutes()).padStart(2, '0')}${String(now.getSeconds()).padStart(2, '0')}`
    saveBlob(blob, `backup_${stamp}.zip`)
    ElMessage.success('备份已开始下载')
  } catch (e) {
    // 拦截器已提示
  } finally {
    backuping.value = false
  }
}

function onLogout() {
  localStorage.removeItem('token')
  localStorage.removeItem('user')
  router.replace('/login')
}
</script>

<style scoped>
.layout {
  height: 100vh;
}
.aside {
  background: #001529;
}
.logo {
  color: #fff;
  font-size: 18px;
  font-weight: 600;
  text-align: center;
  padding: 18px 0;
}
.aside .el-menu {
  border-right: none;
}
.header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  background: #fff;
  border-bottom: 1px solid #eee;
}
.user-info {
  display: flex;
  align-items: center;
  gap: 10px;
}
.actions {
  display: flex;
  gap: 10px;
}

/* 手机窄屏：侧边栏改为顶部横向导航，避免 200px 侧栏在 390px 屏上挤掉主体 */
@media (max-width: 768px) {
  .layout {
    flex-direction: column;
  }
  .aside {
    width: 100% !important;
    height: auto;
  }
  .logo {
    padding: 10px 0;
    font-size: 16px;
  }
  .aside .el-menu {
    display: flex;
  }
  .aside .el-menu-item {
    flex: 1;
    min-width: 0;
    height: 42px;
    line-height: 42px;
    padding: 0 6px !important;
    text-align: center;
    font-size: 13px;
  }
  .header {
    height: auto;
    flex-wrap: wrap;
    gap: 8px;
    padding: 8px 10px;
  }
  .actions .el-button {
    padding: 8px 10px;
    font-size: 13px;
  }
  :deep(.el-main) {
    padding: 10px;
  }
  :deep(.el-table) {
    font-size: 13px;
  }
}
</style>
