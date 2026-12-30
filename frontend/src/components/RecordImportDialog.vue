<template>
  <el-dialog
    :model-value="modelValue"
    class="import-dialog"
    width="560px"
    :show-close="false"
    :close-on-press-escape="false"
  >
    <!-- 和记账弹窗一样自己接管关窗：这个版本的 el-dialog 自带 × 与 Esc 不会回传 modelValue -->
    <template #header>
      <div class="dlg-head">
        <span class="dlg-head-t">导入 Excel</span>
        <button type="button" class="dlg-x" aria-label="关闭此对话框" @click="closeSelf">✕</button>
      </div>
    </template>

    <p class="tip">
      一行一笔往来，列顺序与「导出 Excel」一致：日期、往来对象、对象地址、记录类型、借还类型、方向、事由、类型、金额、明细、备注。
      导入时逐条按手工录入的方式建账：对象没有的先建档，已有的直接复用，每笔都会留下操作日志。提交后先把整张表校验一遍——字段不对，或者跟库里已有记录、本表其他行重复（同一对象、同一天、同一事由算重复），只要有一行这样，整批都不导，改好再导一次即可。
    </p>

    <div class="pick">
      <input autocomplete="off"
        ref="fileInput"
        type="file"
        accept=".xlsx,.xls"
        class="hidden-file"
        @change="onPick"
      />
      <el-button @click="fileInput && fileInput.click()">
        {{ file ? '重新选择' : '选择文件' }}
      </el-button>
      <span v-if="file" class="file-name">{{ file.name }}</span>
      <span v-else class="file-hint">支持 .xlsx / .xls，单次不超过 10MB</span>
    </div>

    <div v-if="result" class="result">
      <div v-if="result.aborted" class="abort-tip">
        校验没通过：{{ result.failedRows }} 行需要先改<template v-if="result.duplicateRows">（其中 {{ result.duplicateRows }} 行是重复的）</template>，本次没有写入任何数据，改好后再导一次。
      </div>
      <div class="stat-row">
        <div class="stat">
          <b class="num">{{ result.totalRows }}</b>
          <em>数据行</em>
        </div>
        <div class="stat ok">
          <b class="num">{{ result.createdRecords }}</b>
          <em>已入账</em>
        </div>
        <div class="stat">
          <b class="num">{{ result.createdContacts }}</b>
          <em>新建对象</em>
        </div>
        <div class="stat">
          <b class="num">{{ result.reusedContacts }}</b>
          <em>复用对象</em>
        </div>
        <div class="stat" :class="{ bad: result.failedRows > 0 }">
          <b class="num">{{ result.failedRows }}</b>
          <em>失败</em>
        </div>
      </div>

      <div v-if="result.failures && result.failures.length" class="fails">
        <div class="fails-head">{{ result.aborted ? "需要先改好的行" : "没导进去的行" }}</div>
        <div v-for="(f, i) in result.failures" :key="i" class="fail-row">
          <span class="row-no num">第 {{ f.rowNo }} 行</span>
          <span class="fail-msg">{{ f.message }}</span>
        </div>
      </div>
    </div>

    <div class="dlg-foot">
      <el-button @click="closeSelf">{{ result ? '完成' : '取消' }}</el-button>
      <el-button type="primary" :loading="importing" :disabled="!file" @click="onImport">
        开始导入
      </el-button>
    </div>
  </el-dialog>
</template>

<script setup>
import { onMounted, onUnmounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { importRecords } from '../api/record'

const props = defineProps({
  modelValue: { type: Boolean, default: false }
})
const emit = defineEmits(['update:modelValue', 'imported'])

const fileInput = ref(null)
const file = ref(null)
const importing = ref(false)
const result = ref(null)

function closeSelf() {
  emit('update:modelValue', false)
}

/* Esc 也自己听，导入进行中不打断 */
function onKeydown(e) {
  if (e.key !== 'Escape' || !props.modelValue || importing.value) return
  closeSelf()
}
onMounted(() => window.addEventListener('keydown', onKeydown))
onUnmounted(() => window.removeEventListener('keydown', onKeydown))

function onPick(e) {
  const picked = e.target.files && e.target.files[0]
  if (!picked) return
  const lower = picked.name.toLowerCase()
  if (!lower.endsWith('.xlsx') && !lower.endsWith('.xls')) {
    ElMessage.error('只支持 .xlsx 或 .xls 文件')
    e.target.value = ''
    return
  }
  // 后端上限 10MB，选文件时就拦一下，别等整个文件传上去再被退回
  if (picked.size > 10 * 1024 * 1024) {
    ElMessage.error('文件太大，单次最多 10MB，请拆分后再导')
    e.target.value = ''
    return
  }
  file.value = picked
  result.value = null
}

async function onImport() {
  if (!file.value || importing.value) return
  importing.value = true
  try {
    const data = await importRecords(file.value)
    result.value = data
    file.value = null
    if (data.createdRecords > 0) emit('imported')
    if (data.aborted) {
      ElMessage.warning(`校验没通过：${data.failedRows} 行需要改，本次没有写入任何数据`)
    } else if (data.failedRows === 0) {
      ElMessage.success(`导入完成，已入账 ${data.createdRecords} 条`)
    } else {
      ElMessage.warning(`导入完成，成功 ${data.createdRecords} 条，失败 ${data.failedRows} 条`)
    }
  } catch (err) {
    // 报错信息由 request.js 的拦截器统一提示，这里只保留弹窗
  } finally {
    importing.value = false
    if (fileInput.value) fileInput.value.value = ''
  }
}
</script>

<style scoped>
.tip {
  margin: 0 0 14px;
  font-size: 12.5px;
  line-height: 1.7;
  color: var(--ink-3);
}

.pick {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 14px 16px;
  border: 1px dashed var(--line);
  border-radius: 12px;
  background: #fbfbfd;
}

.hidden-file {
  display: none;
}

.file-name {
  font-size: 13px;
  color: var(--ink-1, #2f3542);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.file-hint {
  font-size: 12.5px;
  color: var(--ink-3);
}

.abort-tip {
  margin-top: 14px;
  padding: 10px 12px;
  border-radius: 10px;
  background: #fdf1f1;
  color: var(--accent, #cf5c5c);
  font-size: 12.5px;
  line-height: 1.6;
}

.result {
  margin-top: 14px;
}

.stat-row {
  display: flex;
  gap: 8px;
}

.stat {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 2px;
  padding: 10px 4px;
  border-radius: 10px;
  background: var(--brand-soft, #f4f2fe);
}

.stat b {
  font-size: 17px;
  color: var(--brand, #4a2ed6);
}

.stat.ok b {
  color: #4f9a83;
}

.stat.bad b {
  color: var(--accent, #cf5c5c);
}

.stat em {
  font-style: normal;
  font-size: 11.5px;
  color: var(--ink-3);
}

.fails {
  margin-top: 12px;
  max-height: 220px;
  overflow-y: auto;
  border: 1px solid var(--line-2, #eef0f4);
  border-radius: 10px;
  padding: 8px 10px;
}

.fails-head {
  font-size: 12.5px;
  color: var(--ink-3);
  margin-bottom: 6px;
}

.fail-row {
  display: flex;
  gap: 8px;
  font-size: 12.5px;
  line-height: 1.6;
  padding: 3px 0;
  border-bottom: 1px dashed var(--line-2, #eef0f4);
}

.fail-row:last-child {
  border-bottom: none;
}

.row-no {
  flex: none;
  color: var(--ink-3);
}

.fail-msg {
  color: var(--accent, #cf5c5c);
}

.dlg-foot {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 18px;
}

/* 自绘头部：和记账弹窗保持一致 */
.dlg-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.dlg-head-t {
  font-size: 16px;
  font-weight: 600;
}

.dlg-x {
  border: 0;
  background: transparent;
  font-size: 15px;
  line-height: 1;
  color: var(--ink-3);
  cursor: pointer;
  padding: 4px 6px;
  border-radius: 8px;
}

.dlg-x:hover {
  background: #f2f4f8;
  color: var(--ink-1, #2f3542);
}
</style>
