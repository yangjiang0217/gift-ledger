<template>
  <div class="force-page">
    <div class="force-card">
      <h1>先改一下密码</h1>
      <p class="sub">
        这是系统给你的初始密码（或管理员刚重置的口令），只能用来登录，不能拿它看账本。改成自己的密码之后才能进。
      </p>

      <el-form label-position="top" class="force-form" @submit.prevent>
        <el-form-item label="现在的密码">
          <el-input
            v-model="form.oldPassword"
            type="password"
            show-password
            autocomplete="new-password"
            placeholder="系统给的初始密码或管理员刚重置的密码"
            @input="onPwdInput('oldPassword', $event)"
          />
        </el-form-item>
        <el-form-item label="新密码">
          <el-input
            v-model="form.newPassword"
            type="password"
            show-password
            autocomplete="new-password"
            placeholder="12-64 位，大写/小写/数字/符号至少三类"
            @input="onPwdInput('newPassword', $event)"
          />
        </el-form-item>
        <el-form-item label="再输一次">
          <el-input
            v-model="form.confirm"
            type="password"
            show-password
            autocomplete="new-password"
            placeholder="和新密码保持一致"
            @keyup.enter="save"
          />
        </el-form-item>
      </el-form>

      <!-- 逐条说清哪条没过，只报位置不报密码内容 -->
      <p v-if="!form.newPassword" class="note">
        要 12-64 位，大写字母、小写字母、数字、符号里至少三类；不要用键盘上连着的一串、连续数字或字母、重复的字符，也不要用生日、手机号、账号名。
      </p>
      <template v-else-if="violations.length">
        <ul class="bad">
          <li v-for="(v, i) in violations" :key="i">{{ describeViolation(v) }}</li>
        </ul>
        <div v-if="bad.size" class="pos-row" aria-label="不合格位置">
          <span v-for="n in form.newPassword.length" :key="n" class="pos" :class="{ on: bad.has(n) }">{{ n }}</span>
        </div>
      </template>
      <p v-else class="ok">这串密码够强，可以用。</p>

      <el-button
        type="primary"
        size="large"
        class="save-btn"
        :loading="saving"
        :disabled="!!violations.length"
        @click="save"
      >
        改密码并进入账本
      </el-button>

      <p class="foot">
        <a href="#" @click.prevent="logout">换个账号登录</a>
      </p>
    </div>
  </div>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { changeMyPassword } from '../api/user'
import { checkPassword, describeViolation, badPositions } from '../utils/passwordPolicy'

const router = useRouter()
const form = reactive({ oldPassword: '', newPassword: '', confirm: '' })
const saving = ref(false)
const me = ref(JSON.parse(localStorage.getItem('user') || '{}'))
const violations = computed(() => checkPassword(form.newPassword, me.value.username, me.value.realName))
const bad = computed(() => badPositions(violations.value))

/** 只收可见英文字符：中文、空格、全角打不进去，跟登录页同一口径 */
function onPwdInput(key, val) {
  if (!/[^\x21-\x7e]/.test(val)) return
  form[key] = val.replace(/[^\x21-\x7e]/g, '')
  ElMessage.warning('密码只能用英文字母、数字和英文符号，中文、空格和全角符号打不进去')
}

function logout() {
  localStorage.removeItem('token')
  localStorage.removeItem('user')
  router.replace('/login')
}

async function save() {
  if (!form.oldPassword) {
    ElMessage.warning('请填现在的密码')
    return
  }
  if (violations.value.length) {
    ElMessage.warning(describeViolation(violations.value[0]))
    return
  }
  if (form.newPassword !== form.confirm) {
    ElMessage.warning('两次输入的新密码不一样')
    return
  }
  if (form.oldPassword === form.newPassword) {
    ElMessage.warning('新密码不能和现在的密码一样')
    return
  }
  saving.value = true
  try {
    const res = await changeMyPassword({ oldPassword: form.oldPassword, newPassword: form.newPassword })
    if (res && res.token) localStorage.setItem('token', res.token)
    // 标记清掉，守卫不再把人挡回这一页
    const profile = JSON.parse(localStorage.getItem('user') || '{}')
    profile.mustChangePwd = false
    localStorage.setItem('user', JSON.stringify(profile))
    ElMessage.success('密码已修改，可以用了')
    router.replace('/')
  } catch (e) {
    // 原密码不对、策略不过这些后端原话要留在页面上给人看
    if (e?.message) ElMessage.error(e.message)
  } finally {
    saving.value = false
  }
}
</script>

<style scoped>
.force-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px 16px;
  background: var(--bg);
}

.force-card {
  width: 100%;
  max-width: 440px;
  background: var(--panel);
  border: 1px solid var(--line);
  border-radius: 18px;
  box-shadow: var(--shadow-2);
  padding: 30px 28px;
}

.force-card h1 {
  margin: 0;
  font-size: 22px;
  font-weight: 650;
}

.sub {
  margin: 8px 0 22px;
  font-size: 13px;
  line-height: 1.8;
  color: var(--ink-3);
}

.note {
  margin: 0 0 2px;
  font-size: 12.5px;
  line-height: 1.7;
  color: var(--ink-3);
}

.bad {
  margin: 0 0 8px;
  padding-left: 18px;
  font-size: 12.5px;
  line-height: 1.7;
  color: #c45656;
}

.ok {
  margin: 0 0 8px;
  font-size: 12.5px;
  color: #3a9d5d;
}

.pos-row {
  display: flex;
  flex-wrap: wrap;
  gap: 3px;
  margin-bottom: 10px;
}

.pos {
  min-width: 15px;
  padding: 1px 2px;
  font-size: 10px;
  line-height: 1.4;
  text-align: center;
  color: var(--ink-3);
  background: #f2f1f7;
  border-radius: 3px;
}

.pos.on {
  color: #fff;
  background: #c45656;
}

.save-btn {
  width: 100%;
  margin-top: 6px;
  height: 44px;
  font-size: 15px;
}

.foot {
  margin: 14px 0 0;
  text-align: center;
  font-size: 12.5px;
}

.foot a {
  color: var(--ink-3);
}
</style>
