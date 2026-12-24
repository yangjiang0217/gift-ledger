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
        placeholder="搜对象、地址、事由"
        clearable
        :prefix-icon="Search"
      />
      <div class="adv">
        <el-select v-model="query.direction" class="sel" placeholder="全部方向" clearable>
          <el-option label="收到" value="收到" />
          <el-option label="送出" value="送出" />
        </el-select>
        <el-select
          v-model="query.contactId"
          class="sel wide"
          placeholder="全部对象"
          clearable
          filterable
          remote
          :remote-method="searchContacts"
          :loading="contactLoading"
        >
          <el-option
            v-for="c in contacts"
            :key="c.id"
            :label="contactLabel(c)"
            :value="c.id"
          />
        </el-select>
      </div>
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

        <el-table-column label="往来对象" min-width="190">
          <template #default="{ row }">
            <span class="person">
              <span class="avatar-sm">{{ (row.contactName || '?').slice(0, 1) }}</span>
              <span class="who">
                {{ row.contactName || '未指定' }}
                <em v-if="row.contactAddress" class="addr">{{ row.contactAddress }}</em>
              </span>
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
              <span class="who">
                {{ row.contactName || '未指定' }}
                <em v-if="row.contactAddress" class="addr">{{ row.contactAddress }}</em>
              </span>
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

      <el-empty v-if="!loading && !list.length" :image-size="76" description="还没有符合条件的记录，换个筛选试试 ✨">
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
          <div class="reason-wrap">
            <el-input v-model="form.reason" placeholder="结婚 / 满月 / 乔迁 / 生日 / 丧事" />
            <div class="quick-reasons">
              <button
                v-for="r in reasonPresets"
                :key="r"
                type="button"
                class="chip sm"
                :class="{ on: form.reason === r }"
                @click="form.reason = r"
              >
                {{ r }}
              </button>
            </div>
          </div>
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
        <el-form-item label="往来对象">
          <div class="pick-row">
            <el-select
              v-model="form.contactId"
              class="pick-sel"
              placeholder="搜姓名或地址，攒得再多也找得到"
              filterable
              remote
              :remote-method="searchContacts"
              :loading="contactLoading"
            >
              <el-option
                v-for="c in contacts"
                :key="c.id"
                :label="contactLabel(c)"
                :value="c.id"
              />
              <template #empty>
                <div class="sel-empty">没找到就直接新建，不用离开这一笔</div>
              </template>
            </el-select>
            <el-button class="pick-new" @click="openQuickContact">＋ 新建</el-button>
          </div>
          <div v-if="!contacts.length && !contactLoading" class="form-tip">
            对象可能还没建档，点右侧「新建」把姓名地址补上即可
          </div>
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

    <!-- 记账当口就能补建档：对象常常是第一次往来 -->
    <el-dialog
      v-model="newContactVisible"
      title="新建往来对象"
      width="400px"
      append-to-body
      class="quick-contact"
    >
      <el-form :model="newContact" label-width="60px">
        <el-form-item label="姓名">
          <el-input v-model="newContact.name" placeholder="如：张三" />
        </el-form-item>
        <el-form-item label="地址">
          <el-input v-model="newContact.address" placeholder="如：幸福小区 3-2-501" />
          <div class="form-tip">重名时必填，用来区分是哪一位</div>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="newContact.remark" placeholder="选填，如：大舅" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="newContactVisible = false">取消</el-button>
        <el-button type="primary" :loading="newContactSaving" @click="onSaveQuickContact">保存并选中</el-button>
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
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Search } from '@element-plus/icons-vue'
import { pageRecords, createRecord, updateRecord, deleteRecord } from '../api/record'
import { contactOptions, createContact } from '../api/contact'
import { exportRecords, saveBlob } from '../api/backup'

const route = useRoute()
const user = JSON.parse(localStorage.getItem('user') || '{}')
const writable = computed(() => user.role !== 'viewer')

const list = ref([])
const contacts = ref([])
const loading = ref(false)
const total = ref(0)
const query = reactive({ pageNum: 1, pageSize: 20, keyword: '', direction: '', contactId: null })
const dialogVisible = ref(false)
const saving = ref(false)
const form = reactive({
  id: null, contactId: null, recordDate: '', reason: '', giftCategory: '',
  amount: null, giftContent: '', direction: '收到', remark: '', version: null
})

const amountPresets = [200, 300, 500, 800, 1000]
/* 人情往来就那几件事，点一下比手打快 */
const reasonPresets = ['结婚', '满月', '乔迁', '生日', '升学', '丧事', '请客', '过节']

/* 同名对象靠地址区分，下拉里把地址一起显示 */
function contactLabel(c) {
  return c.address ? `${c.name} · ${c.address}` : c.name
}

const filterHint = computed(() => {
  const parts = []
  if (query.keyword) parts.push(`关键字「${query.keyword}」`)
  if (query.direction) parts.push(query.direction)
  const contact = contacts.value.find((c) => c.id === query.contactId)
  if (contact) parts.push(contactLabel(contact))
  return parts.join(' · ')
})

const contactLoading = ref(false)
const contactKeyword = ref('')
let contactTimer = null

/* 对象上千个时不能一次拉全量，输入关键字（姓名或地址）再远程检索 */
async function searchContacts(kw) {
  contactKeyword.value = kw || ''
  if (contactTimer) clearTimeout(contactTimer)
  contactLoading.value = true
  contactTimer = setTimeout(async () => {
    try {
      contacts.value = await contactOptions(kw || '', 20)
    } catch (e) {
      contacts.value = []
    } finally {
      contactLoading.value = false
    }
  }, 220)
}

/* 记账时遇到新对象：就在这一笔里建档，姓名默认取刚才搜的词 */
const newContactVisible = ref(false)
const newContactSaving = ref(false)
const newContact = reactive({ name: '', address: '', remark: '' })

function openQuickContact() {
  Object.assign(newContact, { name: contactKeyword.value || '', address: '', remark: '' })
  newContactVisible.value = true
}

async function onSaveQuickContact() {
  if (!newContact.name || !newContact.name.trim()) {
    ElMessage.warning('请先填姓名')
    return
  }
  newContactSaving.value = true
  try {
    const created = await createContact({
      name: newContact.name.trim(),
      address: newContact.address || '',
      remark: newContact.remark || ''
    })
    contacts.value = [created, ...contacts.value.filter((c) => c.id !== created.id)]
    form.contactId = created.id
    newContactVisible.value = false
    ElMessage.success(`已建档并选中「${created.name}」`)
  } catch (e) {
    // 同名未填地址、同名同地址等冲突由后端返回原因，拦截器已提示
  } finally {
    newContactSaving.value = false
  }
}

async function load() {
  loading.value = true
  try {
    const data = await pageRecords({ ...query })
    list.value = data.records
    total.value = data.total
  } finally {
    loading.value = false
  }
}

/* 条件一改就查，不用每次都点查询按钮；分页改动同样走这里 */
let timer = null
watch(
  () => ({ ...query }),
  () => {
    if (timer) clearTimeout(timer)
    timer = setTimeout(load, 260)
  },
  { deep: true }
)

function resetQuery() {
  query.keyword = ''
  query.direction = ''
  query.contactId = null
  query.pageNum = 1
}

/* 记账基本都是当场记，日期默认今天，改日期是少数情况 */
function today() {
  const d = new Date()
  const p = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`
}

function openCreate() {
  Object.assign(form, {
    id: null,
    contactId: query.contactId || null,
    recordDate: today(),
    reason: '',
    giftCategory: '',
    amount: null,
    giftContent: '',
    direction: '收到',
    remark: '',
    version: null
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
  const who = row.contactAddress ? `${row.contactName || '未指定对象'}（${row.contactAddress}）` : row.contactName || '未指定对象'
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
  const blob = await exportRecords({ ...query })
  saveBlob(blob, '人情记录.xlsx')
  ElMessage.success('已导出')
}

onMounted(() => {
  // 统计页「查看 TA 的全部往来」会带上 contactId 直接筛
  const fromQuery = Number(route.query.contactId || 0)
  if (fromQuery) query.contactId = fromQuery
  searchContacts('')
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

.filters .kw {
  width: 232px;
}

.filters .sel {
  width: 120px;
}

.filters .sel.wide {
  width: 130px;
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
  background: #f4f2fe;
  color: #7d76a6;
  font-size: 12px;
  font-weight: 600;
  flex: none;
}

/* 姓名 + 地址：同名对象靠地址区分 */
.who {
  display: inline-flex;
  flex-direction: column;
  min-width: 0;
  line-height: 1.3;
}

.who .addr {
  font-style: normal;
  font-size: 11.5px;
  color: var(--ink-3);
  max-width: 165px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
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
  color: #7d76a6;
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

.reason-wrap {
  width: 100%;
}

.quick-reasons {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 6px;
}

.quick-reasons .chip.on {
  border-color: var(--brand);
  background: var(--brand-soft);
  color: var(--brand);
}

.pick-row {
  display: flex;
  gap: 8px;
  width: 100%;
}

.pick-sel {
  flex: 1;
  min-width: 0;
}

.pick-new {
  flex: none;
}

@media (max-width: 768px) {
  /* 手机上把新建并排放会把下拉挤窄，改成下拉满宽、按钮整行更好点 */
  .pick-row {
    flex-wrap: wrap;
  }
  .pick-sel {
    flex: 1 1 100%;
  }
  .pick-new {
    flex: 1 1 100%;
  }
}

.sel-empty {
  padding: 10px 12px;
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
    background: linear-gradient(120deg, #4a2ed6, #7b5cff 55%, #2ee6c8);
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
    box-shadow: 0 14px 32px -12px rgba(108, 92, 231, 0.6), 0 0 0 1px rgba(255, 255, 255, 0.35) inset;
    transition: transform 0.14s var(--ease-out), box-shadow 0.14s var(--ease-out);
    animation: fab-breathe 3.2s var(--ease-out) infinite;
  }
  .fab:active {
    transform: scale(0.95);
  }
  @keyframes fab-breathe {
    0%, 100% {
      box-shadow: 0 14px 32px -12px rgba(108, 92, 231, 0.6), 0 0 0 0 rgba(46, 230, 200, 0.4);
    }
    55% {
      box-shadow: 0 14px 32px -12px rgba(108, 92, 231, 0.6), 0 0 0 11px rgba(46, 230, 200, 0);
    }
  }
  @media (prefers-reduced-motion: reduce) {
    .fab {
      animation: none;
    }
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
  .filters .kw {
    width: 100%;
  }
  .adv {
    display: flex;
    flex: 1;
    gap: 8px;
    order: 2;
    min-width: 0;
  }
  .adv .sel,
  .adv .sel.wide,
  .filters .sel,
  .filters .sel.wide {
    flex: 1;
    width: auto;
    min-width: 0;
  }
  .reset {
    order: 3;
    flex: none;
    margin: 0;
    padding: 0 2px;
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
