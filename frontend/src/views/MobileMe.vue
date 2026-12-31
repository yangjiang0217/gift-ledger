<template>
  <div class="me">
    <section class="profile">
      <button type="button" class="avatar-btn" aria-label="换头像" @click="openAvatar">
        <span class="big-avatar" :class="avatarIsImage ? '' : currentPreset">
          <img v-if="avatarIsImage" :src="currentAvatar" alt="" />
          <template v-else>{{ initial }}</template>
        </span>
        <span class="avatar-edit">
          <svg viewBox="0 0 24 24" width="13" height="13" fill="none" stroke="currentColor" stroke-width="2.2">
            <path d="M4 20h4l10-10-4-4L4 16v4z" stroke-linejoin="round" />
          </svg>
        </span>
      </button>
      <div class="who">
        <h2>{{ user.realName || user.username }}</h2>
        <p>
          <span class="chip" :class="role">{{ roleLabel }}</span>
          <span class="account num">{{ user.username }}</span>
        </p>
      </div>
    </section>

    <section class="group">
      <button type="button" class="cell" @click="openName">
        <span class="cell-main">
          <span class="cell-title">我的姓名</span>
          <span class="cell-desc">账本里显示的称呼</span>
        </span>
        <span class="cell-extra">
          {{ user.realName || '未填写' }}
          <span class="arrow">›</span>
        </span>
      </button>

      <button type="button" class="cell" @click="openAvatar">
        <span class="cell-main">
          <span class="cell-title">我的头像</span>
          <span class="cell-desc">选个颜色，或者传一张自己的照片</span>
        </span>
        <span class="cell-extra arrow">›</span>
      </button>

      <button type="button" class="cell" @click="openPwd">
        <span class="cell-main">
          <span class="cell-title">登录密码</span>
          <span class="cell-desc">自己改，需要先填一次原密码</span>
        </span>
        <span class="cell-extra arrow">›</span>
      </button>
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

      <button type="button" class="cell" @click="router.replace('/users')">
        <span class="cell-main">
          <span class="cell-title">用户管理</span>
          <span class="cell-desc">按角色分配权限，不用了随时停用</span>
        </span>
        <span class="cell-extra arrow">›</span>
      </button>

      <button type="button" class="cell" @click="router.replace('/logs')">
        <span class="cell-main">
          <span class="cell-title">操作日志</span>
          <span class="cell-desc">谁改了什么、谁登录过，都记在这里</span>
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
          <span class="cell-desc">账目存在服务器数据库里，换手机也在；想留底用上面的「一键备份下载」</span>
        </span>
      </div>
    </section>

    <button type="button" class="logout" @click="onLogout">退出登录</button>

    <p class="foot">人情账本 · 家里自己用的小账本</p>

    <!-- 换头像 -->
    <el-dialog v-if="avatarVisible" v-model="avatarVisible" title="换头像" class="me-dialog" width="400px">
      <p class="dlg-lead">挑个颜色，或者传一张自己的照片。照片会压到 192×192 存在账本里，备份时一起带走。</p>
      <div class="avatar-grid">
        <button
          v-for="g in presets"
          :key="g"
          type="button"
          class="pick"
          :class="[g, { on: draftAvatar === g }]"
          @click="draftAvatar = g"
        >
          {{ initial }}
        </button>
      </div>
      <div class="upload-row">
        <button type="button" class="upload-btn" @click="fileInput?.click()">
          <svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="1.9">
            <path d="M12 16V4m0 0L8 8m4-4l4 4M5 20h14" stroke-linecap="round" stroke-linejoin="round" />
          </svg>
          上传照片
        </button>
        <button v-if="draftAvatar" type="button" class="ghost-btn" @click="draftAvatar = ''">
          用姓名首字
        </button>
      </div>
      <input autocomplete="off" ref="fileInput" type="file" accept="image/*" hidden @change="onPickFile" />
      <div class="preview">
        <span class="preview-label">效果</span>
        <span class="big-avatar sm" :class="draftIsImage ? '' : draftPresetClass">
          <img v-if="draftIsImage" :src="draftAvatar" alt="" />
          <template v-else>{{ initial }}</template>
        </span>
      </div>
      <template #footer>
        <el-button @click="avatarVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveAvatar">保存头像</el-button>
      </template>
    </el-dialog>

    <!-- 改姓名 -->
    <el-dialog v-if="nameVisible" v-model="nameVisible" title="改姓名" class="me-dialog" width="380px">
      <el-input autocomplete="off" v-model="draftName" maxlength="20" show-word-limit placeholder="如：爸爸" />
      <p class="dlg-note">这个名字只在账本里显示，用来区分谁记的账。</p>
      <template #footer>
        <el-button @click="nameVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveName">保存</el-button>
      </template>
    </el-dialog>

    <!-- 改密码 -->
    <el-dialog v-if="pwdVisible" v-model="pwdVisible" title="改密码" class="me-dialog" width="380px">
      <el-form label-position="top">
        <el-form-item label="原密码">
          <el-input autocomplete="new-password" v-model="pwdForm.oldPassword" type="password" show-password placeholder="现在用的密码" />
        </el-form-item>
        <el-form-item label="新密码">
          <el-input autocomplete="new-password" v-model="pwdForm.newPassword" type="password" show-password placeholder="12-64 位，至少三类字符" />
        </el-form-item>
        <el-form-item label="再输一次">
          <el-input autocomplete="new-password" v-model="pwdForm.confirm" type="password" show-password placeholder="和新密码保持一致" />
        </el-form-item>
      </el-form>
      <ul v-if="pwdForm.newPassword && pwdViolations.length" class="pwd-bad">
        <li v-for="(v, i) in pwdViolations" :key="i">{{ describeViolation(v) }}</li>
      </ul>
      <div v-if="pwdBad.size" class="pwd-pos" aria-label="不合格位置">
        <span v-for="n in pwdForm.newPassword.length" :key="n" class="pos" :class="{ bad: pwdBad.has(n) }">{{ n }}</span>
      </div>
      <p v-else-if="pwdForm.newPassword" class="pwd-ok">强度符合要求</p>
      <p class="dlg-note">改完还能接着用，下次登录请用新密码。忘了密码只能找管理员重置。</p>
      <template #footer>
        <el-button @click="pwdVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" :disabled="!!pwdForm.newPassword && pwdViolations.length > 0" @click="savePwd">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useBackup } from '../composables/useBackup'
import { updateProfile, changeMyPassword } from '../api/user'
import { checkPassword, describeViolation, badPositions } from '../utils/passwordPolicy'
import {
  isAdminRole,
  initialOf,
  avatarIsImage as avatarIsImageFn,
  avatarPresetOf
} from '../utils/profile'
/* 角色文案与用户管理页共用一份，别在这里另抄一张表 */
import { roleText } from '../utils/userRules'

const router = useRouter()
const { backuping, backupNow } = useBackup()

const user = ref(JSON.parse(localStorage.getItem('user') || '{}'))
const role = computed(() => user.value.role || '')
/* 角色能不能写、头像画什么、首字取谁：口径都在 utils/profile.js，与电脑端共用 */
const isAdmin = computed(() => isAdminRole(role.value))
/* 模板里用的是 roleLabel，别和 utils 里同名的 roleText 搅在一起 */
const roleLabel = computed(() => roleText(role.value))
const initial = computed(() => initialOf(user.value))

const presets = ['g1', 'g2', 'g3', 'g4', 'g5', 'g6', 'g7', 'g8']
const currentAvatar = computed(() => user.value.avatar || '')
const avatarIsImage = computed(() => avatarIsImageFn(currentAvatar.value))

const saving = ref(false)
const avatarVisible = ref(false)
const nameVisible = ref(false)
const pwdVisible = ref(false)
const draftAvatar = ref('')
const draftName = ref('')
const pwdForm = reactive({ oldPassword: '', newPassword: '', confirm: '' })
// 边输边校验：违规项带位置，密码内容不回显
const pwdViolations = computed(() => checkPassword(pwdForm.newPassword, user.value.username, user.value.realName))
const pwdBad = computed(() => badPositions(pwdViolations.value))
const fileInput = ref(null)

const draftIsImage = computed(() => avatarIsImageFn(draftAvatar.value))
const presetSet = new Set(presets)
/* 只有预置标识才当 class 用，dataURL 太长了不能进 class */
const currentPreset = computed(() => avatarPresetOf(currentAvatar.value, presets))
const draftPresetClass = computed(() => avatarPresetOf(draftAvatar.value, presets))

function openAvatar() {
  draftAvatar.value = currentAvatar.value || presets[0]
  avatarVisible.value = true
}

function openName() {
  draftName.value = user.value.realName || ''
  nameVisible.value = true
}

function openPwd() {
  Object.assign(pwdForm, { oldPassword: '', newPassword: '', confirm: '' })
  pwdVisible.value = true
}

/* 照片压成 192×192 的 jpeg，存进账本也就十几 KB */
function compressImage(file) {
  return new Promise((resolve, reject) => {
    const url = URL.createObjectURL(file)
    const img = new Image()
    img.onload = () => {
      const size = 192
      const canvas = document.createElement('canvas')
      canvas.width = size
      canvas.height = size
      const ctx = canvas.getContext('2d')
      const side = Math.min(img.width, img.height)
      ctx.drawImage(img, (img.width - side) / 2, (img.height - side) / 2, side, side, 0, 0, size, size)
      URL.revokeObjectURL(url)
      resolve(canvas.toDataURL('image/jpeg', 0.82))
    }
    img.onerror = () => {
      URL.revokeObjectURL(url)
      reject(new Error('图片读不出来'))
    }
    img.src = url
  })
}

async function onPickFile(e) {
  const file = e.target.files && e.target.files[0]
  e.target.value = ''
  if (!file) return
  if (!file.type.startsWith('image/')) {
    ElMessage.warning('请选一张图片')
    return
  }
  try {
    draftAvatar.value = await compressImage(file)
  } catch (err) {
    ElMessage.error('这张图片读不出来，换一张试试')
  }
}

function applyProfile(res) {
  user.value = { ...user.value, realName: res.realName, avatar: res.avatar || '' }
  localStorage.setItem('user', JSON.stringify(user.value))
  // 顶栏头像与名字跟着变
  window.dispatchEvent(new Event('gift:profile-changed'))
}

async function saveAvatar() {
  // 头像选的一样就没必要发请求，也就不会多出一条什么都没变的日志
  if (draftAvatar.value === currentAvatar.value) {
    ElMessage.info('没有改动')
    avatarVisible.value = false
    return
  }
  saving.value = true
  try {
    const res = await updateProfile({
      realName: user.value.realName || user.value.username,
      avatar: draftAvatar.value
    })
    applyProfile(res)
    avatarVisible.value = false
    ElMessage.success('头像已更新')
  } finally {
    saving.value = false
  }
}

async function saveName() {
  const name = draftName.value.trim()
  if (!name) {
    ElMessage.warning('姓名不能为空')
    return
  }
  // 姓名没改就不发请求
  if (name === (user.value.realName || '').trim()) {
    ElMessage.info('没有改动')
    nameVisible.value = false
    return
  }
  saving.value = true
  try {
    const res = await updateProfile({ realName: name, avatar: currentAvatar.value })
    applyProfile(res)
    nameVisible.value = false
    ElMessage.success('已保存')
  } finally {
    saving.value = false
  }
}

async function savePwd() {
  if (!pwdForm.oldPassword) {
    ElMessage.warning('请填原密码')
    return
  }
  if (!pwdForm.newPassword) {
    ElMessage.warning('请填新密码')
    return
  }
  if (pwdViolations.value.length) {
    ElMessage.warning(describeViolation(pwdViolations.value[0]))
    return
  }
  if (pwdForm.newPassword !== pwdForm.confirm) {
    ElMessage.warning('两次输入的新密码不一样')
    return
  }
  saving.value = true
  try {
    const res = await changeMyPassword({ oldPassword: pwdForm.oldPassword, newPassword: pwdForm.newPassword })
    // 改完密码后端会把别处的会话全部踢掉，这一处用换发的新 token 继续用
    if (res && res.token) localStorage.setItem('token', res.token)
    // 同一处：首登/被重置后改的，标记清掉，守卫不再挡回去
    const profile = JSON.parse(localStorage.getItem('user') || '{}')
    if (profile.mustChangePwd) {
      profile.mustChangePwd = false
      localStorage.setItem('user', JSON.stringify(profile))
    }
    pwdVisible.value = false
    ElMessage.success('密码已修改，其它登录的设备已下线')
  } finally {
    saving.value = false
  }
}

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

.avatar-btn {
  position: relative;
  flex: none;
  padding: 0;
  border: none;
  background: none;
  cursor: pointer;
}

.big-avatar {
  width: 54px;
  height: 54px;
  flex: none;
  border-radius: 50%;
  display: grid;
  place-items: center;
  overflow: hidden;
  background: linear-gradient(160deg, #eef5f2, #e0ebe6);
  color: var(--brand);
  font-size: 22px;
  font-weight: 700;
}

.big-avatar.sm {
  width: 52px;
  height: 52px;
  font-size: 21px;
}

.big-avatar img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.big-avatar.g1 { background: linear-gradient(135deg, #7b5cff, #2ee6c8); color: #fff; }
.big-avatar.g2 { background: linear-gradient(135deg, #ff6b9d, #ffa45c); color: #fff; }
.big-avatar.g3 { background: linear-gradient(135deg, #4a8cff, #7bd6ff); color: #fff; }
.big-avatar.g4 { background: linear-gradient(135deg, #ffb03a, #ff6b6b); color: #fff; }
.big-avatar.g5 { background: linear-gradient(135deg, #35c76a, #a8e063); color: #fff; }
.big-avatar.g6 { background: linear-gradient(135deg, #9b5de5, #f15bb5); color: #fff; }
.big-avatar.g7 { background: linear-gradient(135deg, #00b8d9, #5b8def); color: #fff; }
.big-avatar.g8 { background: linear-gradient(135deg, #6c5ce7, #ff9ff3); color: #fff; }

.avatar-edit {
  position: absolute;
  right: -2px;
  bottom: -2px;
  width: 20px;
  height: 20px;
  display: grid;
  place-items: center;
  border-radius: 50%;
  background: var(--grad-brand);
  color: #fff;
  border: 2px solid #fff;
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
  gap: 4px;
  color: var(--ink-3);
  font-size: 13px;
  flex: none;
}

.cell-extra .arrow {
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

/* 弹窗内 */
.dlg-lead {
  margin: 0 0 14px;
  font-size: 13px;
  color: var(--ink-2);
  line-height: 1.7;
}

.dlg-note {
  margin: 10px 0 0;
  font-size: 12.5px;  color: var(--ink-3);
  line-height: 1.7;
}

.avatar-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 12px;
}

.pick {
  width: 100%;
  aspect-ratio: 1;
  border-radius: 50%;
  border: 2px solid transparent;
  color: #fff;
  font-size: 20px;
  font-weight: 700;
  font-family: inherit;
  cursor: pointer;
  transition: transform 0.16s var(--ease-out), box-shadow 0.16s var(--ease-out);
}

.pick.on {
  transform: scale(1.04);
  box-shadow: 0 0 0 3px #fff, 0 0 0 5px var(--brand);
}

.pick.g1 { background: linear-gradient(135deg, #7b5cff, #2ee6c8); }
.pick.g2 { background: linear-gradient(135deg, #ff6b9d, #ffa45c); }
.pick.g3 { background: linear-gradient(135deg, #4a8cff, #7bd6ff); }
.pick.g4 { background: linear-gradient(135deg, #ffb03a, #ff6b6b); }
.pick.g5 { background: linear-gradient(135deg, #35c76a, #a8e063); }
.pick.g6 { background: linear-gradient(135deg, #9b5de5, #f15bb5); }
.pick.g7 { background: linear-gradient(135deg, #00b8d9, #5b8def); }
.pick.g8 { background: linear-gradient(135deg, #6c5ce7, #ff9ff3); }

.upload-row {
  display: flex;
  gap: 10px;
  margin-top: 14px;
}

.upload-btn,
.ghost-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 9px 14px;
  border-radius: 12px;
  border: 1px solid var(--line);
  background: #fff;
  color: var(--ink-2);
  font-family: inherit;
  font-size: 13px;
  font-weight: 550;
  cursor: pointer;
}

.upload-btn {
  border-color: rgba(123, 92, 255, 0.35);
  color: var(--brand);
  background: var(--brand-soft);
}

.preview {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 16px;
  padding-top: 14px;
  border-top: 1px dashed var(--line);
}

.preview-label {
  font-size: 12.5px;
  color: var(--ink-3);
}

:deep(.me-dialog) {
  max-width: 92vw;
  border-radius: 18px;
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
  .avatar-grid {
    gap: 14px;
  }
}

/* 口令校验：逐条列问题，位置条只显示序号 */
.pwd-bad {
  margin: 0 0 8px;
  padding-left: 18px;
  font-size: 12.5px;
  line-height: 1.7;
  color: #c45656;
}

.pwd-ok {
  margin: 0 0 8px;
  font-size: 12.5px;
  color: #3a9d5d;
}

.pwd-pos {
  display: flex;
  flex-wrap: wrap;
  gap: 2px;
  margin: 0 0 8px;
  font-family: ui-monospace, Menlo, Consolas, monospace;
  font-size: 11px;
}

.pwd-pos .pos {
  min-width: 16px;
  height: 16px;
  line-height: 16px;
  text-align: center;
  border-radius: 3px;
  color: var(--ink-3);
  background: rgba(0, 0, 0, 0.04);
}

.pwd-pos .pos.bad {
  color: #fff;
  background: #c45656;
}
</style>
