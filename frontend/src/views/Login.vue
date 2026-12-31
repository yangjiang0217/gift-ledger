<template>
  <div class="login-page">
    <section class="brand">
      <div class="brand-inner">
        <div class="brand-mark">
          <span class="dot a"></span>
          <span class="dot b"></span>
        </div>
        <h1>人情账本</h1>
        <p class="tagline">家里的人情往来，一笔一笔记清楚。谁家办过事、随了多少、该还多少，随时能翻。</p>
        <ul class="points">
          <li>往来记录按对象、按月自动汇总</li>
          <li>只读账号可分享给家里长辈查看</li>
          <li>管理员可一键导出备份</li>
        </ul>
      </div>
    </section>

    <section class="form-side">
      <div class="form-card">
        <h2>登录</h2>
        <p class="sub">使用家庭账号进入账本</p>

        <!-- 账号密码由家里人自己记，不让浏览器记与自动填 -->
        <el-form :model="form" autocomplete="off" @submit.prevent>
          <el-form-item label="账号" label-position="top">
            <el-input
              v-model="form.username"
              name="ledger-account"
              placeholder="请输入账号"
              size="large"
              autocomplete="off"
            />
          </el-form-item>
          <el-form-item label="密码" label-position="top">
            <el-input
              v-model="form.password"
              type="password"
              show-password
              placeholder="请输入密码"
              size="large"
              name="ledger-secret"
              autocomplete="new-password"
              @input="onPasswordInput"
              @keyup.enter="onLogin"
            />
          </el-form-item>
          <el-button type="primary" size="large" :loading="loading" class="login-btn" @click="onLogin">
            登录
          </el-button>
        </el-form>

        <div v-if="isDemo" class="demo-box">
          <div class="demo-title">演示账号（点一行填入）</div>
          <button
            v-for="a in demoAccounts"
            :key="a.username"
            type="button"
            class="demo-row"
            @click="fill(a)"
          >
            <span class="who">{{ a.label }}<em>{{ a.username }}</em></span>
            <span class="role">{{ a.role }}</span>
            <span class="pwd">{{ a.password }}</span>
          </button>
          <div class="demo-note">演示数据保存在本机浏览器，清空浏览器数据即恢复初始示例。</div>
        </div>
      </div>
    </section>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { login } from '../api/auth'
import { DEMO_MODE } from '../mock/demoAdapter'

const router = useRouter()
const route = useRoute()
const form = reactive({ username: '', password: '' })
const loading = ref(false)
const isDemo = DEMO_MODE

const demoAccounts = [
  { username: 'admin', password: 'admin123', label: '爸爸', role: '管理员' },
  { username: 'luru', password: 'luru123456', label: '妈妈', role: '录入' },
  { username: 'zhidu', password: 'zhidu123456', label: '小姨', role: '只读' }
]

function fill(account) {
  form.username = account.username
  form.password = account.password
}

/**
 * 密码框只收可见英文字符：中文、全角、表情、空格当场去掉并提示，
 * 避免打完一串才提交、又看到「账号或密码错误」。
 */
function onPasswordInput(val) {
  if (!/[^\x21-\x7e]/.test(val)) return
  form.password = val.replace(/[^\x21-\x7e]/g, '')
  ElMessage.warning('密码只能用英文字母、数字和英文符号，中文、空格和全角符号打不进去')
}

async function onLogin() {
  if (!form.username || !form.password) {
    ElMessage.warning('请输入账号和密码')
    return
  }
  if (/[^\x21-\x7e]/.test(form.password)) {
    ElMessage.warning('密码只能用英文字母、数字和英文符号，不能有中文、空格、全角字符或表情')
    return
  }
  loading.value = true
  try {
    const data = await login(form)
    // token 只放它自己的那一格，别跟着 user 再存一份；后面个人资料刷新覆盖 user 时也不会把这个字段留成 null
    const { token, ...profile } = data
    localStorage.setItem('token', token)
    localStorage.setItem('user', JSON.stringify(profile))
    // 初始口令或被重置的口令：只能用来改密码，直接送到改密码页，不让人先看到账本
    if (profile.mustChangePwd) {
      router.replace('/first-change')
      return
    }
    /* 登录前想去哪就回哪；只认站内以单个斜杠开头的路径，防止被拼上外部地址 */
    const back = route.query.redirect
    const safe = typeof back === 'string' && back.startsWith('/') && !back.startsWith('//') ? back : '/'
    router.replace(safe)
  } catch (e) {
    // 登录失败要在原地给人看原因（账号或密码错误、账号已停用），不能静默丢掉
    ElMessage.error(e?.message || '登录失败，请稍后再试')
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login-page {
  min-height: 100vh;
  display: grid;
  grid-template-columns: 1.1fr 1fr;
  background: var(--bg);
}

/* 左侧品牌区 */
.brand {
  position: relative;
  display: flex;
  align-items: center;
  padding: 56px 64px;
  overflow: hidden;
  background:
    radial-gradient(900px 480px at 12% 18%, #eeebff 0%, rgba(238, 235, 255, 0) 62%),
    radial-gradient(700px 420px at 88% 82%, #e2fbf6 0%, rgba(226, 251, 246, 0) 60%),
    #f5f3fd;
}

.brand::after {
  content: '';
  position: absolute;
  inset: auto -150px -150px auto;
  width: 340px;
  height: 340px;
  border-radius: 50%;
  border: 1px solid rgba(196, 188, 232, 0.45);
}

.brand-inner {
  position: relative;
  max-width: 460px;
}

.brand-mark {
  display: flex;
  gap: 6px;
  margin-bottom: 22px;
}

.dot {
  width: 14px;
  height: 14px;
  border-radius: 4px;
}

.dot.a {
  background: var(--brand);
}

.dot.b {
  background: var(--accent);
}

.brand h1 {
  margin: 0 0 14px;
  font-size: 38px;
  line-height: 1.2;
  letter-spacing: -1px;
  font-weight: 700;
}

.tagline {
  margin: 0 0 26px;
  font-size: 15px;
  line-height: 1.9;
  color: var(--ink-2);
}

.points {
  margin: 0;
  padding: 0;
  list-style: none;
  display: grid;
  gap: 10px;
}

.points li {
  position: relative;
  padding-left: 18px;
  font-size: 13.5px;
  color: var(--ink-2);
}

.points li::before {
  content: '';
  position: absolute;
  left: 0;
  top: 9px;
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--brand);
  opacity: 0.55;
}

/* 右侧表单 */
.form-side {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 40px 24px;
}

.form-card {
  width: 100%;
  max-width: 380px;
  background: var(--panel);
  border: 1px solid var(--line);
  border-radius: 18px;
  box-shadow: var(--shadow-2);
  padding: 32px 28px;
}

.form-card h2 {
  margin: 0;
  font-size: 22px;
  font-weight: 650;
}

.form-card .sub {
  margin: 6px 0 22px;
  font-size: 13px;
  color: var(--ink-3);
}

.login-btn {
  width: 100%;
  margin-top: 4px;
  height: 44px;
  font-size: 15px;
}

/* 演示账号 */
.demo-box {
  margin-top: 24px;
  padding-top: 16px;
  border-top: 1px dashed var(--line);
}

.demo-title {
  font-size: 12px;
  color: var(--ink-3);
  margin-bottom: 8px;
}

.demo-row {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
  padding: 8px 10px;
  margin-bottom: 6px;
  border: 1px solid var(--line);
  border-radius: var(--radius-sm);
  background: #faf9ff;
  font-family: inherit;
  font-size: 13px;
  color: var(--ink-2);
  cursor: pointer;
  text-align: left;
  transition: border-color 0.15s, background 0.15s;
}

.demo-row:hover {
  border-color: #cfc7f2;
  background: var(--brand-soft);
}

.demo-row .who {
  font-weight: 600;
  color: var(--ink);
  display: inline-flex;
  align-items: baseline;
  gap: 6px;
}

.demo-row .who em {
  font-style: normal;
  font-weight: 400;
  font-size: 11.5px;
  color: var(--ink-3);
}

.demo-row .role {
  font-size: 12px;
  color: var(--brand);
}

.demo-row .pwd {
  margin-left: auto;
  font-size: 12px;
  color: var(--ink-3);
}

.demo-note {
  margin-top: 10px;
  font-size: 12px;
  line-height: 1.7;
  color: var(--ink-3);
}

/* ===== 视觉增强：光斑、渐变标题、玻璃表单卡 ===== */
.brand::before {
  content: '';
  position: absolute;
  top: -18%;
  right: -14%;
  width: 520px;
  height: 520px;
  border-radius: 50%;
  background: radial-gradient(circle at 42% 42%, rgba(123, 92, 255, 0.36), rgba(123, 92, 255, 0) 68%);
  filter: blur(6px);
  pointer-events: none;
}

.brand-inner {
  animation: rise-in 0.6s var(--ease-out) both;
}

.brand h1 {
  font-size: 42px;
  font-weight: 800;
  letter-spacing: -1.8px;
  background: linear-gradient(120deg, #4a2ed6 0%, #7b5cff 46%, #2ee6c8 100%);
  -webkit-background-clip: text;
  background-clip: text;
  color: transparent;
}

.brand-mark .dot {
  box-shadow: 0 8px 20px -10px rgba(108, 92, 231, 0.6);
}

.points li::before {
  background: var(--grad-brand);
  opacity: 1;
  width: 7px;
  height: 7px;
}

.form-card {
  position: relative;
  background: rgba(255, 255, 255, 0.78);
  backdrop-filter: blur(18px);
  border: 1px solid rgba(255, 255, 255, 0.75);
  box-shadow:
    0 30px 70px -42px rgba(30, 22, 80, 0.5),
    0 1px 0 rgba(255, 255, 255, 0.9) inset;
  animation: rise-in 0.55s var(--ease-out) 0.08s both;
}

.form-card::before {
  content: '';
  position: absolute;
  top: 0;
  left: 28px;
  right: 28px;
  height: 3px;
  border-radius: 0 0 4px 4px;
  background: var(--grad-brand);
}

.demo-row {
  transition: border-color 0.16s, background 0.16s, transform 0.16s;
}

.demo-row:hover {
  transform: translateX(2px);
  box-shadow: 0 8px 20px -16px rgba(30, 22, 80, 0.45);
}

/* 窄屏：只保留表单 */
@media (max-width: 900px) {
  .login-page {
    grid-template-columns: 1fr;
  }
  .brand {
    display: none;
  }
  .form-side {
    min-height: 100vh;
    padding: 24px 16px;
  }
  .form-card {
    max-width: 420px;
    box-shadow: var(--shadow-1);
  }
}
</style>
