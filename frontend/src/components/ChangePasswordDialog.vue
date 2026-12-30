<template>
  <el-dialog
    v-if="modelValue"
    :model-value="modelValue"
    title="改密码"
    width="420px"
    class="pwd-dialog"
    @update:model-value="close"
  >
    <el-form label-width="auto" class="pwd-form" @submit.prevent>
      <el-form-item label="原密码">
        <el-input autocomplete="new-password" v-model="form.oldPassword" type="password" show-password placeholder="现在用的密码" />
      </el-form-item>
      <el-form-item label="新密码">
        <el-input autocomplete="new-password" v-model="form.newPassword" type="password" show-password placeholder="至少 6 位" />
      </el-form-item>
      <el-form-item label="再输一次">
        <el-input autocomplete="new-password" v-model="form.confirm" type="password" show-password placeholder="和新密码保持一致" @keyup.enter="save" />
      </el-form-item>
    </el-form>
    <p class="pwd-note">改完这一处不用重登，别的设备上已登录的会被踢下线；下次登录请用新密码。</p>
    <template #footer>
      <el-button @click="close(false)">取消</el-button>
      <el-button type="primary" :loading="saving" @click="save">保存</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { changeMyPassword } from '../api/user'

const props = defineProps({
  modelValue: { type: Boolean, default: false }
})
const emit = defineEmits(['update:modelValue'])

const form = reactive({ oldPassword: '', newPassword: '', confirm: '' })
const saving = ref(false)

// 每次打开都清空，避免上一次输的密码留在框里
watch(
  () => props.modelValue,
  (open) => {
    if (open) {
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
  if (!form.newPassword || form.newPassword.length < 6) {
    ElMessage.warning('新密码至少 6 位')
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
</style>
