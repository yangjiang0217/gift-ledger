<template>
  <el-dialog
    v-if="modelValue"
    :model-value="modelValue"
    title="改密码"
    width="460px"
    class="pwd-dialog"
    @update:model-value="close"
  >
    <el-form label-width="auto" class="pwd-form" @submit.prevent>
      <el-form-item label="原密码">
        <el-input autocomplete="new-password" v-model="form.oldPassword" type="password" show-password placeholder="现在用的密码" />
      </el-form-item>
      <el-form-item label="新密码">
        <el-input
          autocomplete="new-password"
          v-model="form.newPassword"
          type="password"
          show-password
          placeholder="12-64 位，至少三类字符"
        />
      </el-form-item>
      <el-form-item label="再输一次">
        <el-input autocomplete="new-password" v-model="form.confirm" type="password" show-password placeholder="和新密码保持一致" @keyup.enter="save" />
      </el-form-item>
    </el-form>

    <!-- 逐条说清哪条规则没过，只说第几位，不回显密码内容 -->
    <p v-if="!form.newPassword" class="pwd-note">
      要 12-64 位，大写字母、小写字母、数字、符号里至少三类；不要用键盘上连着的一串、连续数字或字母、重复的字符，也不要用生日、手机号、账号名。
    </p>
    <template v-else-if="violations.length">
      <ul class="pwd-bad">
        <li v-for="(v, i) in violations" :key="i">{{ describeViolation(v) }}</li>
      </ul>
      <!-- 位置标红：只标某一段有问题的，整串问题在上面文字里说明 -->
      <div v-if="bad.size" class="pwd-pos" aria-label="不合格位置">
        <span
          v-for="n in form.newPassword.length"
          :key="n"
          class="pos"
          :class="{ bad: bad.has(n) }"
          :title="bad.has(n) ? '这一位在违规片段里' : ''"
        >{{ n }}</span>
      </div>
    </template>
    <p v-else-if="form.newPassword" class="pwd-ok">强度符合要求</p>

    <p class="pwd-note">改完这一处不用重登，别的设备上已登录的会被踢下线；下次登录请用新密码。</p>
    <template #footer>
      <el-button @click="close(false)">取消</el-button>
      <el-button type="primary" :loading="saving" :disabled="!!form.newPassword && violations.length > 0" @click="save">保存</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { changeMyPassword } from '../api/user'
import { checkPassword, describeViolation, badPositions } from '../utils/passwordPolicy'

const props = defineProps({
  modelValue: { type: Boolean, default: false }
})
const emit = defineEmits(['update:modelValue'])

const form = reactive({ oldPassword: '', newPassword: '', confirm: '' })
const saving = ref(false)
/** 当前登录人，用来拦「密码等于账号名/姓名」；每次打开重读，换账号登录后不会用旧值 */
const me = ref(JSON.parse(localStorage.getItem('user') || '{}'))

// 边输边算，位置不合规立刻标出来
const violations = computed(() => checkPassword(form.newPassword, me.value.username, me.value.realName))
const bad = computed(() => badPositions(violations.value))

// 每次打开都清空，避免上一次输的密码留在框里
watch(
  () => props.modelValue,
  (open) => {
    if (open) {
      me.value = JSON.parse(localStorage.getItem('user') || '{}')
      form.oldPassword = ''
      form.newPassword = ''
      form.confirm = ''
    }
  }
)

function close(v) {
  emit('update:modelValue', typeof v === 'boolean' ? v : false)
}

async function save() {
  if (!form.oldPassword) {
    ElMessage.warning('请填原密码')
    return
  }
  if (!form.newPassword) {
    ElMessage.warning('请填新密码')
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
  saving.value = true
  try {
    const res = await changeMyPassword({ oldPassword: form.oldPassword, newPassword: form.newPassword })
    // 改完密码后端会把别处的会话全部踢掉，这一处用换发的新 token 继续用
    if (res && res.token) localStorage.setItem('token', res.token)
    // 首登/被重置后改的，这里把标记清掉，避免守卫下次又把人挡回改密码页
    const profile = JSON.parse(localStorage.getItem('user') || '{}')
    if (profile.mustChangePwd) {
      profile.mustChangePwd = false
      localStorage.setItem('user', JSON.stringify(profile))
    }
    close(false)
    ElMessage.success('密码已修改，其它登录的设备已下线')
  } finally {
    saving.value = false
  }
}
</script>

<style scoped>
.pwd-form :deep(.el-form-item__label) {
  font-size: 13px;
  color: var(--ink-2);
  padding-right: 12px;
}

.pwd-note {
  margin: 0 0 2px;
  font-size: 12.5px;
  line-height: 1.6;
  color: var(--ink-3);
}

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

/* 位置条：只显示序号，不显示字符 */
.pwd-pos {
  display: flex;
  flex-wrap: wrap;
  gap: 2px;
  margin: 0 0 10px;
  font-family: ui-monospace, Menlo, Consolas, monospace;
  font-size: 11px;
}

.pos {
  min-width: 16px;
  height: 16px;
  line-height: 16px;
  text-align: center;
  border-radius: 3px;
  color: var(--ink-3);
  background: rgba(0, 0, 0, 0.04);
}

.pos.bad {
  color: #fff;
  background: #c45656;
}
</style>
