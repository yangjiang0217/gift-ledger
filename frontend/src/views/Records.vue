<template>
  <div class="page page-fill">
    <div class="app-sticky">
    <div class="page-head">
      <div>
        <h2 class="page-title">往来记录</h2>
        <p class="page-sub">
          共 <span class="num">{{ total }}</span> 笔
          <template v-if="filterHint">· {{ filterHint }}</template>
        </p>
      </div>
      <div class="head-ops">
        <el-button @click="onExport">导出 Excel</el-button>
        <el-button v-if="writable" type="primary" class="add-inline" @click="openCreate">新增记录</el-button>
      </div>
    </div>

    <div class="panel filters">
      <el-input
        v-model="query.keyword"
        class="kw"
        placeholder="搜对象、事由、明细"
        clearable
        :prefix-icon="Search"
      />
      <div class="adv" :class="{ open: showAdv }">
        <el-select v-model="query.direction" class="sel" placeholder="全部方向" clearable>
          <el-option label="收到" value="收到" />
          <el-option label="送出" value="送出" />
        </el-select>
        <el-select v-model="query.contactId" class="sel wide" placeholder="全部对象" clearable>
          <el-option v-for="c in contacts" :key="c.id" :label="c.name" :value="c.id" />
        </el-select>
        <el-date-picker
          v-model="dateRange"
          class="range"
          type="daterange"
          range-separator="至"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          value-format="YYYY-MM-DD"
        />
      </div>
      <div class="quick">
        <button
          v-for="q in quickTabs"
          :key="q.key"
          type="button"
          class="chip"
          :class="{ on: quick === q.key }"
          @click="applyQuick(q.key)"
        >
          {{ q.label }}
        </button>
      </div>
      <button type="button" class="chip adv-toggle" :class="{ on: showAdv || advCount > 0 }" @click="showAdv = !showAdv">
        筛选<em v-if="advCount">·{{ advCount }}</em>
      </button>
      <el-button text class="reset" @click="resetQuery">重置</el-button>
    </div>
    </div>

    <div class="panel list-panel">
      <el-table
        v-if="list.length || loading"
        v-loading="loading"
        :data="list"
        row-key="id"
        class="record-table desk-table"
      >
        <el-table-column prop="recordDate" label="日期" width="108">
          <template #default="{ row }">
            <span class="num date-cell">{{ row.recordDate }}</span>
          </template>
        </el-table-column>

        <el-table-column label="往来对象" min-width="120">
          <template #default="{ row }">
            <span class="person">
              <span class="avatar-sm">{{ (row.contactName || '?').slice(0, 1) }}</span>
              {{ row.contactName || '未指定' }}
            </span>
          </template>
        </el-table-column>

        <el-table-column label="方向" width="88">
          <template #default="{ row }">
            <span class="dir" :class="row.direction === '收到' ? 'in' : 'out'">
              <span class="dot"></span>{{ row.direction }}
            </span>
          </template>
        </el-table-column>

        <el-table-column prop="reason" label="事由" min-width="92">
          <template #default="{ row }">
            <span class="reason">{{ row.reason || '—' }}</span>
          </template>
        </el-table-column>

        <el-table-column prop="giftCategory" label="类型" min-width="88">
          <template #default="{ row }">
            <span v-if="row.giftCategory" class="kind">{{ row.giftCategory }}</span>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>

        <el-table-column label="金额" width="118" align="right">
          <template #default="{ row }">
            <span class="amount num" :class="row.direction === '收到' ? 'in' : 'out'">
              {{ row.amount != null ? '¥' + Number(row.amount).toFixed(2) : '—' }}
            </span>
          </template>
        </el-table-column>

        <el-table-column label="明细" min-width="140" class-name="hide-sm">
          <template #default="{ row }">
            <span class="sub-text">{{ row.giftContent || '—' }}</span>
          </template>
        </el-table-column>

        <el-table-column label="备注" min-width="130" class-name="hide-sm">
          <template #default="{ row }">
            <span class="sub-text">{{ row.remark || '—' }}</span>
          </template>
        </el-table-column>

        <el-table-column v-if="writable" label="操作" width="116" align="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" @click="onDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>

      <!-- 窄屏列表：表格列太多，手机上改用两行卡片 -->
      <div v-if="list.length" class="m-list">
        <article v-for="row in list" :key="'m' + row.id" class="m-item">
          <div class="m-top">
            <span class="person">
              <span class="avatar-sm">{{ (row.contactName || '?').slice(0, 1) }}</span>
              {{ row.contactName || '未指定' }}
            </span>
            <span class="amount num" :class="row.direction === '收到' ? 'in' : 'out'">
              {{ row.amount != null ? '¥' + Number(row.amount).toFixed(2) : '—' }}
            </span>
          </div>
          <div class="m-meta">
            <span class="num">{{ row.recordDate }}</span>
            <span class="dir" :class="row.direction === '收到' ? 'in' : 'out'">
              <span class="dot"></span>{{ row.direction }}
            </span>
            <span v-if="row.reason">{{ row.reason }}</span>
            <span v-if="row.giftCategory" class="kind">{{ row.giftCategory }}</span>
          </div>
          <div v-if="row.giftContent || row.remark" class="m-extra">
            {{ [row.giftContent, row.remark].filter(Boolean).join(' · ') }}
          </div>
          <div v-if="writable" class="m-ops">
            <el-button link type="primary" size="small" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" size="small" @click="onDelete(row)">删除</el-button>
          </div>
        </article>
      </div>

      <el-empty v-if="!loading && !list.length" :image-size="76" description="还没有符合条件的记录">
        <el-button v-if="writable" type="primary" @click="openCreate">记一笔</el-button>
        <el-button v-else text @click="resetQuery">清空筛选条件</el-button>
      </el-empty>

      <div v-if="total > query.pageSize" class="pager-row">
        <span class="total-hint">第 {{ query.pageNum }} 页</span>
        <el-pagination
          v-model:current-page="query.pageNum"
          v-model:page-size="query.pageSize"
          :page-sizes="[10, 20, 50]"
          :total="total"
          layout="sizes, prev, pager, next"
          background
        />
      </div>
    </div>

    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑记录' : '新增记录'" width="480px">
      <el-form :model="form" label-width="80px">
        <el-form-item label="往来对象">
          <el-select v-model="form.contactId" placeholder="选择对象" style="width: 100%">
            <el-option v-for="c in contacts" :key="c.id" :label="c.name" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="日期">
          <el-date-picker v-model="form.recordDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
        </el-form-item>
        <el-form-item label="方向">
          <el-radio-group v-model="form.direction">
            <el-radio value="收到">收到</el-radio>
            <el-radio value="送出">送出</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="事由">
          <el-input v-model="form.reason" placeholder="结婚 / 满月 / 乔迁 / 生日 / 丧事" />
        </el-form-item>
        <el-form-item label="类型">
          <el-select v-model="form.giftCategory" placeholder="选择类型" style="width: 100%">
            <el-option label="现金" value="现金" />
            <el-option label="实物" value="实物" />
            <el-option label="烟酒" value="烟酒" />
            <el-option label="请客" value="请客" />
            <el-option label="其他" value="其他" />
          </el-select>
        </el-form-item>
        <el-form-item label="金额">
          <el-input-number v-model="form.amount" :precision="2" :min="0" style="width: 100%" />
          <div class="quick-amounts">
            <button v-for="v in amountPresets" :key="v" type="button" class="chip sm" @click="form.amount = v">
              {{ v }}
            </button>
          </div>
        </el-form-item>
        <el-form-item label="明细">
          <el-input v-model="form.giftContent" placeholder="物品名称 / 说明" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="onSave">保存</el-button>
      </template>
    </el-dialog>

    <button v-if="writable" type="button" class="fab" aria-label="新增记录" @click="openCreate">
      <svg viewBox="0 0 24 24" width="24" height="24" fill="none" stroke="currentColor" stroke-width="2.2">
        <path d="M12 5v14M5 12h14" stroke-linecap="round" />
      </svg>
    </button>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Search } from '@element-plus/icons-vue'
import { pageRecords, createRecord, updateRecord, deleteRecord } from '../api/record'
import { listContacts } from '../api/contact'
import { exportRecords, saveBlob } from '../api/backup'

const user = JSON.parse(localStorage.getItem('user') || '{}')
const writable = computed(() => user.role !== 'viewer')

const list = ref([])
const contacts = ref([])
const loading = ref(false)
const total = ref(0)
const dateRange = ref([])
const showAdv = ref(false)

/* 高级筛选里已设置的条件个数，用于按钮上的角标 */
const advCount = computed(() => {
  let n = 0
  if (query.direction) n += 1
  if (query.contactId) n += 1
  if (dateRange.value && dateRange.value.length === 2) n += 1
  return n
})
const quick = ref('all')
const query = reactive({ pageNum: 1, pageSize: 20, keyword: '', direction: '', contactId: null })
const dialogVisible = ref(false)
const saving = ref(false)
const form = reactive({
  id: null, contactId: null, recordDate: '', reason: '', giftCategory: '',
  amount: null, giftContent: '', direction: '收到', remark: '', version: null
})

const quickTabs = [
  { key: 'all', label: '全部' },
  { key: 'month', label: '本月' },
  { key: 'year', label: '今年' }
]
const amountPresets = [200, 300, 500, 800, 1000]

const filterHint = computed(() => {
  const parts = []
  if (query.keyword) parts.push(`关键字「${query.keyword}」`)
  if (query.direction) parts.push(query.direction)
  const contact = contacts.value.find((c) => c.id === query.contactId)
  if (contact) parts.push(contact.name)
  if (dateRange.value && dateRange.value.length === 2) {
    parts.push(`${dateRange.value[0]} 至 ${dateRange.value[1]}`)
  }
  return parts.join(' · ')
})

async function loadContacts() {
  contacts.value = await listContacts('')
}

async function load() {
  loading.value = true
  try {
    const params = { ...query }
    if (dateRange.value && dateRange.value.length === 2) {
      params.startDate = dateRange.value[0]
      params.endDate = dateRange.value[1]
    }
    const data = await pageRecords(params)
    list.value = data.records
    total.value = data.total
  } finally {
    loading.value = false
  }
}

/* 条件一改就查，不用每次都点查询按钮；分页改动同样走这里 */
let timer = null
watch(
  [() => ({ ...query }), dateRange],
  () => {
    if (timer) clearTimeout(timer)
    timer = setTimeout(load, 260)
  },
  { deep: true }
)

function pad(n) {
  return String(n).padStart(2, '0')
}

function applyQuick(key) {
  quick.value = key
  const now = new Date()
  if (key === 'all') {
    dateRange.value = []
    return
  }
  if (key === 'month') {
    const start = `${now.getFullYear()}-${pad(now.getMonth() + 1)}-01`
    const end = `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(new Date(now.getFullYear(), now.getMonth() + 1, 0).getDate())}`
    dateRange.value = [start, end]
    return
  }
  dateRange.value = [`${now.getFullYear()}-01-01`, `${now.getFullYear()}-12-31`]
}

function resetQuery() {
  query.keyword = ''
  query.direction = ''
  query.contactId = null
  query.pageNum = 1
  quick.value = 'all'
  dateRange.value = []
}

function openCreate() {
  Object.assign(form, {
    id: null, contactId: null, recordDate: '', reason: '', giftCategory: '',
    amount: null, giftContent: '', direction: '收到', remark: '', version: null
  })
  dialogVisible.value = true
}

function openEdit(row) {
  Object.assign(form, row)
  dialogVisible.value = true
}

async function onSave() {
  if (!form.contactId) {
    ElMessage.warning('请选择往来对象')
    return
  }
  if (!form.recordDate) {
    ElMessage.warning('请选择日期')
    return
  }
  saving.value = true
  try {
    if (form.id) {
      await updateRecord(form)
    } else {
      await createRecord(form)
    }
    ElMessage.success('保存成功')
    dialogVisible.value = false
    query.pageNum = 1
    load()
  } finally {
    saving.value = false
  }
}

async function onDelete(row) {
  const who = row.contactName || '未指定对象'
  await ElMessageBox.confirm(
    `确定删除「${who} · ${row.recordDate} · ${row.reason || '未填事由'}」这条记录吗？删除后不可恢复。`,
    '删除记录',
    { type: 'warning', confirmButtonText: '确定删除', cancelButtonText: '取消' }
  )
  await deleteRecord(row.id)
  ElMessage.success('已删除')
  load()
}

async function onExport() {
  const params = { ...query }
  if (dateRange.value && dateRange.value.length === 2) {
    params.startDate = dateRange.value[0]
    params.endDate = dateRange.value[1]
  }
  const blob = await exportRecords(params)
  saveBlob(blob, '人情记录.xlsx')
  ElMessage.success('已导出')
}

onMounted(() => {
  loadContacts()
  load()
})
</script>

<style scoped>
.head-ops {
  display: flex;
  gap: 8px;
}

/* 筛选区 */
.filters {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  padding: 14px 16px;
  margin-bottom: 14px;
}

.adv {
  display: contents;
}

.adv-toggle {
  display: none;
}

.filters .kw {
  width: 232px;
}

.filters .sel {
  width: 120px;
}

.filters .sel.wide {
  width: 130px;
}

.filters .range {
  width: 260px;
}

.quick {
  display: flex;
  gap: 6px;
  margin-left: auto;
}

.chip {
  border: 1px solid var(--line);
  background: #fff;
  color: var(--ink-2);
  border-radius: 999px;
  padding: 5px 12px;
  font-size: 12.5px;
  font-family: inherit;
  cursor: pointer;
  transition: all 0.15s;
}

.chip:hover {
  border-color: #cddcd6;
  color: var(--brand);
}

.chip.on {
  background: var(--brand-soft);
  border-color: #bcd9cf;
  color: var(--brand);
  font-weight: 600;
}

.chip.sm {
  padding: 3px 9px;
  font-size: 12px;
}

.reset {
  color: var(--ink-3);
}

/* 列表 */
.list-panel {
  padding: 4px 16px 14px;
}

.date-cell {
  color: var(--ink-2);
}

.person {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}

.avatar-sm {
  width: 24px;
  height: 24px;
  border-radius: 50%;
  display: grid;
  place-items: center;
  background: #f1efe9;
  color: #7a6f60;
  font-size: 12px;
  font-weight: 600;
  flex: none;
}

.dir {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
}

.dir .dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
}

.dir.in {
  color: var(--brand);
}

.dir.in .dot {
  background: #4f9a83;
}

.dir.out {
  color: var(--accent);
}

.dir.out .dot {
  background: #cf8b5e;
}

.reason {
  font-weight: 500;
}

.kind {
  display: inline-block;
  padding: 1px 8px;
  border-radius: 6px;
  background: #f5f2ec;
  color: #7a6f60;
  font-size: 12px;
}

.muted {
  color: var(--ink-3);
}

.amount {
  font-weight: 650;
  font-size: 14px;
}

.amount.in {
  color: var(--brand);
}

.amount.out {
  color: var(--accent);
}

.sub-text {
  color: var(--ink-3);
  font-size: 13px;
}

.m-list {
  display: none;
}

.m-item {
  padding: 12px 2px;
  border-bottom: 1px solid var(--line-2);
}

.m-item:last-child {
  border-bottom: none;
}

.m-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.m-meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-top: 6px;
  font-size: 12.5px;
  color: var(--ink-3);
}

.m-extra {
  margin-top: 4px;
  font-size: 12.5px;
  color: var(--ink-3);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.m-ops {
  display: flex;
  justify-content: flex-end;
  gap: 6px;
  margin-top: 6px;
}

.pager-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 4px 2px;
}

.total-hint {
  font-size: 12.5px;
  color: var(--ink-3);
}

.quick-amounts {
  display: flex;
  gap: 6px;
  margin-top: 8px;
}

/* 手机 */
/* 悬浮新增：只在 App 外壳下出现 */
.fab {
  display: none;
}

@media (max-width: 768px) {
  /* 页面不整体滚动：标题与筛选固定，只有列表区域滚动 */
  .page-fill {
    display: flex;
    flex-direction: column;
    height: 100%;
    min-height: 0;
  }
  .app-sticky {
    flex: none;
    margin: 0 0 10px;
  }
  .app-sticky .page-head {
    margin-bottom: 8px;
  }
  .app-sticky .page-title {
    font-size: 21px;
    background: linear-gradient(120deg, #14372e, #1f6f5c 55%, #2f9e7e);
    -webkit-background-clip: text;
    background-clip: text;
    color: transparent;
  }
  .add-inline {
    display: none;
  }
  .fab {
    display: grid;
    place-items: center;
    position: fixed;
    right: 16px;
    bottom: calc(78px + env(safe-area-inset-bottom));
    width: 54px;
    height: 54px;
    border: none;
    border-radius: 50%;
    background-image: var(--grad-brand);
    color: #fff;
    cursor: pointer;
    z-index: 40;
    box-shadow: 0 14px 32px -12px rgba(31, 111, 92, 0.9), 0 0 0 1px rgba(255, 255, 255, 0.35) inset;
    transition: transform 0.14s var(--ease-out), box-shadow 0.14s var(--ease-out);
  }
  .fab:active {
    transform: scale(0.95);
  }
  .page-head {
    align-items: flex-start;
  }
  .head-ops :deep(.el-button) {
    padding: 7px 10px;
    font-size: 13px;
  }
  .filters {
    gap: 8px;
    padding: 12px;
  }
  .filters .kw,
  .filters .range {
    width: 100%;
  }
  .adv {
    display: none;
    width: 100%;
    order: 5;
    flex-wrap: wrap;
    gap: 8px;
  }
  .adv.open {
    display: flex;
  }
  .adv .range {
    width: 100%;
  }
  .adv-toggle {
    display: inline-flex;
    align-items: center;
    gap: 2px;
    order: 3;
  }
  .adv-toggle em {
    font-style: normal;
  }
  .filters .sel,
  .filters .sel.wide {
    flex: 1;
    width: auto;
    min-width: 110px;
  }
  .quick {
    margin-left: 0;
    order: 3;
  }
  .reset {
    order: 4;
    margin-left: auto;
  }
  .list-panel {
    flex: 1;
    min-height: 0;
    overflow-y: auto;
    overscroll-behavior: contain;
    -webkit-overflow-scrolling: touch;
    scrollbar-width: none;
    padding: 2px 12px calc(88px + env(safe-area-inset-bottom));
  }
  .list-panel::-webkit-scrollbar {
    width: 0;
    height: 0;
  }
  .desk-table {
    display: none;
  }
  .m-list {
    display: block;
  }
  .list-panel :deep(.hide-sm) {
    display: none;
  }
  .pager-row {
    flex-direction: column;
    align-items: stretch;
    gap: 8px;
  }
  .pager-row :deep(.el-pagination) {
    justify-content: center;
  }
  .total-hint {
    text-align: center;
  }
}
</style>
