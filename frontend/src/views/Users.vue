<template>
  <div>
    <div class="page-head">
      <div>
        <h2 class="page-title">用户管理</h2>
        <p class="page-sub">按角色分配权限，加几个都行，不用了随时停用</p>
      </div>
      <el-button type="primary" @click="openCreate">新增用户</el-button>
    </div>

    <div class="panel roles">
      <div class="role-item">
        <span class="badge admin">管理员</span>
        <span class="desc">全部权限：录入、删除、用户管理、一键备份下载</span>
      </div>
      <div class="role-item">
        <span class="badge normal">录入</span>
        <span class="desc">可增删改往来记录与对象，看不到用户管理与备份</span>
      </div>
      <div class="role-item">
        <span class="badge viewer">只读</span>
        <span class="desc">只能查看与导出，不能修改任何数据</span>
      </div>
    </div>

    <div v-loading="loading" class="panel user-panel">
      <div v-for="row in list" :key="row.id" class="user-row">
        <span class="avatar">{{ (row.realName || row.username || '?').slice(0, 1) }}</span>
        <div class="ident">
          <span class="nick">
            {{ row.realName || row.username }}
            <em v-if="row.id === currentUserId" class="me">本人</em>
          </span>
          <span class="account num">{{ row.username }}</span>
        </div>
        <span class="badge" :class="row.role">{{ roleText(row.role) }}</span>
        <div class="ops">
          <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
          <el-button link type="danger" :disabled="row.id === currentUserId" @click="onDelete(row)">
            删除
          </el-button>
        </div>
      </div>

      <el-empty v-if="!loading && !list.length" :image-size="70" description="还没有其他用户" />
    </div>

    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑用户' : '新增用户'" width="420px">
      <el-form :model="form" label-width="90px">
        <el-form-item label="账号">
          <el-input v-model="form.username" :disabled="!!form.id" placeholder="登录账号" />
        </el-form-item>
        <el-form-item label="姓名">
          <el-input v-model="form.realName" placeholder="如：妈妈" />
        </el-form-item>
        <el-form-item label="角色">
          <el-select v-model="form.role" style="width: 100%">
            <el-option label="管理员" value="admin" />
            <el-option label="录入" value="normal" />
            <el-option label="只读" value="viewer" />
          </el-select>
        </el-form-item>
        <el-form-item :label="form.id ? '重置密码' : '密码'">
          <el-input
            v-model="form.password"
            type="password"
            show-password
            :placeholder="form.id ? '留空表示不修改密码' : '至少 6 位'"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="onSave">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { listUsers, createUser, updateUser, deleteUser } from '../api/user'

const currentUser = JSON.parse(localStorage.getItem('user') || '{}')
const currentUserId = currentUser.userId

const list = ref([])
const loading = ref(false)
const dialogVisible = ref(false)
const saving = ref(false)
const form = reactive({ id: null, username: '', realName: '', role: 'normal', password: '' })

const roleText = (r) => ({ admin: '管理员', normal: '录入', viewer: '只读' }[r] || r)

async function load() {
  loading.value = true
  try {
    list.value = await listUsers()
  } finally {
    loading.value = false
  }
}

function openCreate() {
  Object.assign(form, { id: null, username: '', realName: '', role: 'normal', password: '' })
  dialogVisible.value = true
}

function openEdit(row) {
  Object.assign(form, { id: row.id, username: row.username, realName: row.realName, role: row.role, password: '' })
  dialogVisible.value = true
}

async function onSave() {
  if (!form.username) {
    ElMessage.warning('账号不能为空')
    return
  }
  if (!form.id && (!form.password || form.password.length < 6)) {
    ElMessage.warning('密码至少 6 位')
    return
  }
  saving.value = true
  try {
    if (form.id) {
      await updateUser(form)
    } else {
      await createUser(form)
    }
    ElMessage.success('保存成功')
    dialogVisible.value = false
    load()
  } finally {
    saving.value = false
  }
}

async function onDelete(row) {
  await ElMessageBox.confirm(
    `确定删除用户「${row.username}」吗？该账号将立即无法登录。`,
    '删除用户',
    { type: 'warning', confirmButtonText: '确定删除', cancelButtonText: '取消' }
  )
  await deleteUser(row.id)
  ElMessage.success('已删除')
  load()
}

onMounted(load)
</script>

<style scoped>
.roles {
  display: grid;
  gap: 8px;
  padding: 14px 16px;
  margin-bottom: 14px;
}

.role-item {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 13px;
  color: var(--ink-2);
}

.role-item .desc {
  color: var(--ink-3);
}

.badge {
  display: inline-block;
  min-width: 46px;
  text-align: center;
  padding: 2px 9px;
  border-radius: 7px;
  font-size: 12px;
  font-weight: 550;
  background: #f4f2fe;
  color: #7d76a6;
  flex: none;
}

.badge.admin {
  background: var(--accent-soft);
  color: var(--accent);
}

.badge.normal {
  background: var(--brand-soft);
  color: var(--brand);
}

.badge.viewer {
  background: #eef1f5;
  color: #5f6f84;
}

.user-panel {
  padding: 6px 16px;
}

.user-row {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 0;
  border-bottom: 1px solid var(--line-2);
}

.user-row:last-child {
  border-bottom: none;
}

.avatar {
  width: 36px;
  height: 36px;
  flex: none;
  border-radius: 11px;
  display: grid;
  place-items: center;
  background: #f4f2fe;
  color: #7d76a6;
  font-weight: 650;
}

.ident {
  display: flex;
  flex-direction: column;
  min-width: 0;
  flex: 1;
}

.nick {
  font-size: 14px;
  font-weight: 600;
  display: flex;
  align-items: center;
  gap: 6px;
}

.me {
  font-style: normal;
  font-size: 11px;
  color: var(--ink-3);
  border: 1px solid var(--line);
  border-radius: 5px;
  padding: 0 5px;
}

.account {
  font-size: 12.5px;
  color: var(--ink-3);
}

.ops {
  display: flex;
  gap: 6px;
}

@media (max-width: 560px) {
  .role-item {
    align-items: flex-start;
    gap: 8px;
  }
  .role-item .desc {
    line-height: 1.55;
  }
  .role-item .badge {
    margin-top: 1px;
  }
  .user-row {
    flex-wrap: wrap;
  }
  .ops {
    width: 100%;
    justify-content: flex-end;
  }
}
</style>
