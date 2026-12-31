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
        <span class="desc">全部权限：录入与删改往来、用户管理、一键备份下载</span>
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
        <span v-if="isBuiltin(row)" class="builtin-tag">内置</span>
        <span class="state" :class="row.status === 0 ? 'off' : 'on'">
          {{ row.status === 0 ? '已停用' : '启用中' }}
        </span>
        <div class="ops">
          <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
          <el-button
            link
            type="warning"
            :disabled="row.id === currentUserId"
            :title="row.id === currentUserId ? selfPwdHint : ''"
            @click="onResetPassword(row)"
          >
            重置密码
          </el-button>
          <el-button
            v-if="row.status === 0"
            link
            type="success"
            @click="onToggleStatus(row, 1)"
          >
            启用
          </el-button>
          <el-button
            v-else
            link
            type="danger"
            :disabled="row.id === currentUserId || isBuiltin(row)"
            :title="isBuiltin(row) ? '内置管理员不能停用' : (row.id === currentUserId ? '不能停用当前登录账号' : '')"
            @click="onToggleStatus(row, 0)"
          >
            停用
          </el-button>
        </div>
      </div>

      <el-empty v-if="!loading && !list.length" :image-size="70" description="还没有其他用户" />
    </div>

    <el-dialog v-if="dialogVisible" v-model="dialogVisible" :title="form.id ? '编辑用户' : '新增用户'" width="420px">
      <el-form :model="form" label-width="auto" class="user-form">
        <el-form-item label="账号">
          <el-input autocomplete="off" v-model="form.username" :disabled="!!form.id" maxlength="50" placeholder="登录账号" />
        </el-form-item>
        <el-form-item label="姓名">
          <el-input autocomplete="off" v-model="form.realName" maxlength="50" placeholder="如：妈妈" />
        </el-form-item>
        <el-form-item label="角色">
          <el-select v-model="form.role" :disabled="roleLocked" style="width: 100%">
            <el-option label="管理员" value="admin" />
            <el-option label="录入" value="normal" />
            <el-option label="只读" value="viewer" />
          </el-select>
        </el-form-item>
      </el-form>
      <!-- 说明文字放到表单外，跟左边的标签同一列起头、通栏走到底，不再单独挤一行 -->
      <div class="dlg-notes">
        <p v-if="!form.id" class="pwd-tip">密码不用填，保存后系统生成一个随机密码，只显示这一次。</p>
        <p v-if="roleLocked" class="pwd-tip">内置管理员的角色固定为管理员，不能改。</p>
        <p v-if="form.id && String(form.id) === String(currentUserId)" class="pwd-tip">
          要改自己的密码：{{ isPhone ? '到「我的 → 登录密码」' : '点右上角账号 →「改密码」' }}，那里要填原密码；这里只能重置成系统随机密码。
        </p>
        <p v-else-if="form.id" class="pwd-tip">要改这个账号的密码用列表里的「重置密码」，系统随机生成。</p>
      </div>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" :disabled="!dirty" @click="onSave">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-if="resetVisible" v-model="resetVisible" :title="resetInfo.mode === 'create' ? '账号已建好' : '新的登录密码'" width="420px">
      <p class="reset-lead">
        <template v-if="resetInfo.mode === 'create'">
          「{{ resetInfo.name }}（{{ resetInfo.username }}）」的密码由系统生成，登录后必须先改掉。
        </template>
        <template v-else>
          「{{ resetInfo.name }}（{{ resetInfo.username }}）」的密码已重置，旧密码立刻作废。
        </template>
      </p>
      <div class="reset-pwd num">{{ resetInfo.password }}</div>
      <p class="reset-note">系统随机生成，只显示这一次。请当面或私下发给本人：本人登录后只能先改成自己的密码，改完才进得去账本。</p>
      <template #footer>
        <el-button @click="resetVisible = false">关闭</el-button>
        <el-button type="primary" @click="copyPassword">复制密码</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, onUnmounted, reactive, ref, computed } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { listUsers, createUser, updateUser, changeUserStatus, resetUserPassword } from '../api/user'

const currentUser = JSON.parse(localStorage.getItem('user') || '{}')
const currentUserId = currentUser.userId

/* 初始化时自带的管理员，后端也拦着不让改角色、不让停用 */
const BUILTIN_ADMIN = 'admin'
const isBuiltin = (row) => !!row && row.username === BUILTIN_ADMIN

const list = ref([])
const loading = ref(false)
const dialogVisible = ref(false)
const saving = ref(false)
const form = reactive({ id: null, username: '', realName: '', role: 'normal' })
const resetVisible = ref(false)
const resetInfo = reactive({ mode: 'reset', name: '', username: '', password: '' })

const roleLocked = computed(() => !!form.id && form.username === BUILTIN_ADMIN)

/* 编辑账号时的快照：姓名和角色都没动就不用保存，按钮置灰、请求也不发 */
const origin = ref(null)
const dirty = computed(() => {
  if (!form.id || !origin.value) return true
  return (form.realName || '').trim() !== origin.value.realName
    || form.role !== origin.value.role
})

/* 电脑端没有「我的」那一页，改自己的密码在右上角账号菜单里，文案按端区分 */
const isPhone = ref(window.innerWidth <= 768)
const onResize = () => {
  isPhone.value = window.innerWidth <= 768
}
onMounted(() => window.addEventListener('resize', onResize))
onUnmounted(() => window.removeEventListener('resize', onResize))
const selfPwdHint = computed(() =>
  isPhone.value ? '本人改密码请到「我的 → 登录密码」' : '本人改密码点右上角账号 →「改密码」'
)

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
  Object.assign(form, { id: null, username: '', realName: '', role: 'normal' })
  origin.value = null
  dialogVisible.value = true
}

function openEdit(row) {
  Object.assign(form, { id: row.id, username: row.username, realName: row.realName, role: row.role })
  origin.value = { realName: (row.realName || '').trim(), role: row.role }
  dialogVisible.value = true
}

async function onSave() {
  if (!form.username) {
    ElMessage.warning('账号不能为空')
    return
  }
  // 编辑时什么都没改：不发请求，直接收起弹窗
  if (form.id && !dirty.value) {
    ElMessage.info('没有改动')
    dialogVisible.value = false
    return
  }
  saving.value = true
  try {
    if (form.id) {
      // 编辑资料和改密码是两件事：编辑请求里不带密码，改密码走「重置密码」
      const { id, username, realName, role } = form
      await updateUser({ id, username, realName, role })
      ElMessage.success('保存成功')
      dialogVisible.value = false
      load()
    } else {
      // 建号不填密码：后端生成随机密码并只在这一次返回，前端弹窗给管理员抄给本人
      const { id, ...info } = form
      const pwd = await createUser(info)
      Object.assign(resetInfo, {
        mode: 'create',
        name: form.realName || form.username,
        username: form.username,
        password: pwd
      })
      dialogVisible.value = false
      load()
      resetVisible.value = true
    }
  } finally {
    saving.value = false
  }
}

/* 确认框点「取消」是 reject，这里统一接住：否则会留下一条未处理的 Promise 拒绝，
   控制台报错、也说不清是操作失败还是用户自己取消。返回 true 才继续往下做 */
async function askConfirm(message, title, options) {
  try {
    await ElMessageBox.confirm(message, title, options)
    return true
  } catch (e) {
    return false
  }
}

async function onResetPassword(row) {
  if (row.id === currentUserId) {
    ElMessage.info(selfPwdHint.value + '，那里要填原密码')
    return
  }
  const ok = await askConfirm(
    `确定重置「${row.realName || row.username}」的密码吗？系统会随机生成一个新的，原来的密码立刻作废；这个账号正在登录的设备也会被踢下线，本人下次登录必须先改成自己的密码。`,
    '重置密码',
    { type: 'warning', confirmButtonText: '确定重置', cancelButtonText: '取消' }
  )
  if (!ok) return
  const pwd = await resetUserPassword(row.id)
  Object.assign(resetInfo, {
    mode: 'reset',
    name: row.realName || row.username,
    username: row.username,
    password: pwd
  })
  resetVisible.value = true
}

async function copyPassword() {
  try {
    await navigator.clipboard.writeText(resetInfo.password)
    ElMessage.success('密码已复制')
  } catch (e) {
    ElMessage.warning('复制失败，请手动选中上面的密码')
  }
}

async function onToggleStatus(row, status) {
  const disabling = status === 0
  const ok = await askConfirm(
    disabling
      ? `确定停用「${row.realName || row.username}」吗？停用后这个账号立刻登录不了，之前记的往来记录都还在，随时可以恢复启用。`
      : `确定恢复启用「${row.realName || row.username}」吗？恢复后可以正常登录使用。`,
    disabling ? '停用账号' : '启用账号',
    {
      type: 'warning',
      confirmButtonText: disabling ? '确定停用' : '确定启用',
      confirmButtonClass: disabling ? 'el-button--danger' : '',
      cancelButtonText: '取消'
    }
  )
  if (!ok) return
  await changeUserStatus(row.id, status)
  ElMessage.success(disabling ? '已停用' : '已启用')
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

/* 表单：标签在左、输入框在右，标签宽度按最长那条自适应，
   不再固定 90px 留出一大块空档，左边标签贴着弹窗边、右边输入框贴右边，两边一样宽 */
.user-form :deep(.el-form-item__label) {
  font-size: 13px;
  color: var(--ink-2);
  padding-right: 12px;
}

/* 表单里的说明文字：表单下面单独一块，和标签同一列起头、通栏到底边 */
.dlg-notes {
  display: flex;
  flex-direction: column;
  gap: 2px;
  margin: 0 0 2px;
}

.pwd-tip {
  margin: 0;
  font-size: 12.5px;
  color: var(--ink-3);
  line-height: 1.6;
}

.reset-lead {
  margin: 0 0 10px;
  font-size: 13.5px;
  color: var(--ink-2);
}

.reset-pwd {
  padding: 14px 16px;
  border-radius: 12px;
  background: #faf9ff;
  border: 1px dashed rgba(123, 92, 255, 0.35);
  font-size: 20px;
  font-weight: 700;
  letter-spacing: 1.5px;
  color: var(--brand);
  text-align: center;
  user-select: all;
}

.reset-note {
  margin: 10px 0 0;
  font-size: 12.5px;
  color: var(--ink-3);
  line-height: 1.7;
}

.state {
  flex: none;
  font-size: 12px;
  padding: 2px 8px;
  border-radius: 8px;
}

.state.on {
  color: #0f9d7a;
  background: rgba(46, 230, 200, 0.14);
}

.state.off {
  color: var(--ink-3);
  background: rgba(155, 150, 184, 0.14);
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

/* 内置管理员：角色与状态都锁死，列表里给个标记免得有人找不到入口 */
.builtin-tag {
  flex: none;
  font-size: 11px;
  color: #8a6b2f;
  background: rgba(255, 196, 74, 0.18);
  border-radius: 6px;
  padding: 1px 7px;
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
