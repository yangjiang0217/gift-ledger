<template>
  <div class="page page-fill fill-list">
    <div class="app-sticky">
      <div class="page-head">
        <div>
          <h2 class="page-title">借还</h2>
          <p class="page-sub">
            亲友之间的钱只记流水：借出、收回、借入、偿还各记一条，余额自己轧
          </p>
        </div>
        <div class="head-ops">
          <el-button @click="onExport">{{ isPhone ? '导出' : '导出 Excel' }}</el-button>
        </div>
      </div>

      <div class="kind-tabs">
        <button type="button" @click="goRecords">人情往来</button>
        <button type="button" class="on">借还</button>
      </div>

      <div class="panel sum-row">
        <div class="sum in">
          <span class="k">应收<i class="k-sub"> · 他欠我</i></span>
          <b class="v num">¥{{ money(summary.receivable) }}</b>
          <em>{{ summary.debtorCount }} 人</em>
        </div>
        <div class="sum out">
          <span class="k">应付<i class="k-sub"> · 我欠他</i></span>
          <b class="v num">¥{{ money(summary.payable) }}</b>
          <em>{{ summary.creditorCount }} 人</em>
        </div>
        <div class="sum net">
          <span class="k">净债权</span>
          <b class="v num" :class="summary.net < 0 ? 'neg' : ''">{{ netText(summary.net) }}</b>
          <em>{{ summary.net === 0 ? '两清' : summary.net > 0 ? '整体是别人欠我' : '整体是我欠人' }}</em>
        </div>
      </div>

      <!-- 桌面：按对象的余额表，点一行筛他的流水 -->
      <div
        v-if="summary.contacts.length"
        class="panel who-panel"
        :class="{ 'at-end': whoAtEnd, 'at-start': whoAtStart }"
      >
        <div class="who-head">
          <span>按对象看余额</span>
          <em>点一行就筛出他的往来，再点同一张卡回全部</em>
        </div>
        <!-- 滚动条用 Element 自己的 el-scrollbar：悬停才显、细圆角、不占位置 -->
        <el-scrollbar
          ref="whoScrollRef"
          class="who-scroll"
          :height="isPhone ? 'auto' : '66px'"
          :wrap-style="whoMask"
          @scroll="onWhoScroll"
          @wheel="onWhoWheel"
        >
          <div class="who-track">
            <button
              v-for="c in summary.contacts"
              :key="c.contactId"
              type="button"
              class="who-item"
              :class="{ on: query.contactId === c.contactId, zero: c.net === 0 }"
              @click="pickContact(c)"
            >
              <span class="avatar-sm">{{ (c.contactName || '?').slice(0, 1) }}</span>
              <span class="who-txt">
                <b>{{ c.contactName || '未指定' }}</b>
                <em v-if="c.contactAddress">{{ c.contactAddress }}</em>
              </span>
              <span class="who-net num" :class="c.net > 0 ? 'in' : c.net < 0 ? 'out' : 'muted'">
                {{ c.net === 0 ? '已清' : netText(c.net) }}
              </span>
            </button>
          </div>
        </el-scrollbar>
      </div>

      <div class="panel filters">
        <el-input autocomplete="off"
          v-model="query.keyword"
          class="kw"
          placeholder="搜对象、地址、备注"
          clearable
          :prefix-icon="Search"
        />
        <el-select v-model="query.debtSubType" class="sel" placeholder="全部类型" clearable>
          <el-option label="借出" value="lend" />
          <el-option label="收回" value="collect" />
          <el-option label="借入" value="borrow" />
          <el-option label="偿还" value="repay" />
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
          @visible-change="onContactDropdown"
        >
          <el-option v-for="c in contacts" :key="c.id" :label="contactLabel(c)" :value="c.id" />
        </el-select>
        <label class="show-void">
          <el-switch v-model="query.includeVoided" size="small" @change="onVoidedChange" />
          <span>显示已作废</span>
        </label>
        <el-button text class="reset" @click="resetQuery">重置</el-button>
      </div>
    </div>

    <div class="panel list-panel" :class="{ loading }">
      <el-table
        v-if="list.length || loading"
        :data="list"
        row-key="id"
        class="debt-table desk-table"
        :row-class-name="rowClass"
      >
        <el-table-column prop="recordDate" label="日期" width="118">
          <template #default="{ row }">
            <span class="num date-cell">{{ row.recordDate }}</span>
          </template>
        </el-table-column>

        <el-table-column label="往来对象" :min-width="compact ? 168 : 200">
          <template #default="{ row }">
            <span class="person">
              <span class="avatar-sm">{{ (row.contactName || '?').slice(0, 1) }}</span>
              <span class="who">
                <span class="nm-row">
                  <span class="nm">{{ row.contactName || '未指定' }}</span>
                  <em v-if="row.status === 0" class="void-badge">已作废</em>
                </span>
                <em v-if="row.contactAddress" class="addr">{{ row.contactAddress }}</em>
              </span>
            </span>
          </template>
        </el-table-column>

        <el-table-column label="类型" width="96">
          <template #default="{ row }">
            <span class="dtype" :class="row.debtSubType">{{ debtLabel(row.debtSubType) }}</span>
          </template>
        </el-table-column>

        <el-table-column label="金额" width="118" align="right">
          <template #default="{ row }">
            <span class="amount num" :class="row.debtSubType">
              {{ signOf(row.debtSubType) }}¥{{ money(row.amount) }}
            </span>
          </template>
        </el-table-column>

        <el-table-column v-if="!narrow" label="备注" min-width="200">
          <template #default="{ row }">
            <span class="sub-text" :title="row.remark || ''">{{ row.remark || '—' }}</span>
          </template>
        </el-table-column>

        <el-table-column v-if="writable" label="操作" width="116" align="right">
          <template #default="{ row }">
            <el-button v-if="row.status === 0" link type="success" @click="onToggleStatus(row, 1)">
              恢复
            </el-button>
            <template v-else>
              <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
              <el-button link type="danger" @click="onToggleStatus(row, 0)">作废</el-button>
            </template>
          </template>
        </el-table-column>
      </el-table>

      <!-- 窄屏：两行卡片 -->
      <div v-if="list.length" class="m-list">
        <article
          v-for="row in list"
          :key="'m' + row.id"
          class="m-item"
          :class="{ voided: row.status === 0 }"
        >
          <div class="m-top">
            <span class="person">
              <span class="avatar-sm">{{ (row.contactName || '?').slice(0, 1) }}</span>
              <span class="who">
                <span class="nm-row">
                  <span class="nm">{{ row.contactName || '未指定' }}</span>
                  <em v-if="row.status === 0" class="void-badge">已作废</em>
                </span>
                <em v-if="row.contactAddress" class="addr">{{ row.contactAddress }}</em>
              </span>
            </span>
            <span class="amount num" :class="row.debtSubType">
              {{ signOf(row.debtSubType) }}¥{{ money(row.amount) }}
            </span>
          </div>
          <div class="m-meta">
            <span class="num">{{ row.recordDate }}</span>
            <span class="dtype" :class="row.debtSubType">{{ debtLabel(row.debtSubType) }}</span>
          </div>
          <div v-if="row.remark" class="m-extra">{{ row.remark }}</div>
          <div v-if="writable" class="m-ops">
            <el-button v-if="row.status === 0" link type="success" size="small" @click="onToggleStatus(row, 1)">
              恢复
            </el-button>
            <template v-else>
              <el-button link type="primary" size="small" @click="openEdit(row)">编辑</el-button>
              <el-button link type="danger" size="small" @click="onToggleStatus(row, 0)">作废</el-button>
            </template>
          </div>
        </article>
      </div>

      <el-empty
        v-if="!loading && !list.length"
        :image-size="76"
        :description="emptyText"
      />

    </div>

    <!-- 分页钉在列表外：手机上流水自己滚，页码不跟着滚走 -->    <div v-if="total > query.pageSize" class="pager-row">
      <span class="total-hint">第 {{ query.pageNum }} 页</span>
      <ListPager
        v-model:page-num="query.pageNum"
        v-model:page-size="query.pageSize"
        :page-sizes="[10, 20, 50]"
        :total="total"
      />
    </div>

    <RecordDialog
      v-if="dialogVisible"
      v-model="dialogVisible"
      :record="editing"
      :default-contact-id="query.contactId"
      default-kind="debt"
      @saved="onSaved"
    />
  </div>
</template>

<script setup>
import { computed, nextTick, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Search } from '@element-plus/icons-vue'
import { pageDebts, debtSummary, changeRecordStatus } from '../api/record'
import { contactOptions } from '../api/contact'
import { exportRecords, saveBlob } from '../api/backup'
import RecordDialog from '../components/RecordDialog.vue'
/* 分页：桌面上是完整页码，手机上收成上一页/下一页，见组件内说明 */
import ListPager from '../components/ListPager.vue'

const router = useRouter()
const user = JSON.parse(localStorage.getItem('user') || '{}')
const writable = computed(() => user.role !== 'viewer')

const list = ref([])
const total = ref(0)
const loading = ref(false)
const summary = ref({
  receivable: 0,
  payable: 0,
  net: 0,
  debtorCount: 0,
  creditorCount: 0,
  contacts: []
})

const query = reactive({
  pageNum: 1,
  pageSize: 20,
  keyword: '',
  debtSubType: '',
  contactId: null,
  includeVoided: false
})

/* 空列表分两种：本来就没记过借还，还是筛选没命中；文案分开，不然筛到空会以为记录没了 */
const emptyText = computed(() => {
  const filtered = !!String(query.keyword || '').trim() || !!query.debtSubType || !!query.contactId
  return filtered
    ? '没有符合条件的借还记录，换个筛选试试'
    : '还没有借还记录，借出/还钱都记一条，余额自己会轧出来 💸'
})

/* 流水与汇总各一个请求序号：晚发先回的回包直接丢掉，免得列表显示上一次的筛选结果 */
let listSeq = 0
let summarySeq = 0

const whoScrollRef = ref(null)
const whoAtEnd = ref(false)
const whoAtStart = ref(true)

/* el-scrollbar 真正的滚动容器在 wrapRef 上，量和滚都取这个 */
function whoWrap() {
  return whoScrollRef.value?.wrapRef || null
}
function onWhoScroll() {
  const el = whoWrap()
  if (!el) return
  whoAtStart.value = el.scrollLeft <= 2
  whoAtEnd.value =
    el.scrollWidth <= el.clientWidth + 1 || el.scrollLeft + el.clientWidth >= el.scrollWidth - 4
}

/* 鼠标滚轮竖着滚在这里转成横着滚，滚动条太细不好点，滚轮更快 */
function onWhoWheel(e) {
  const el = whoWrap()
  if (!el || el.scrollWidth <= el.clientWidth + 1) return
  if (Math.abs(e.deltaY) <= Math.abs(e.deltaX)) return
  e.preventDefault()
  el.scrollLeft += e.deltaY
  onWhoScroll()
}

/* 桌面窗口窄于 1200 时收掉备注列，别把「操作」挤出屏幕 */
const narrow = ref(window.innerWidth < 1200)
/* 更窄时把固定的日期、金额列各收一点，让六列正好压进可视区，操作列不用横向滚动 */
const compact = ref(window.innerWidth < 1060)
/* 手机上按钮文案收短：导出 Excel → 导出，和记录页保持一致 */
const isPhone = ref(window.innerWidth <= 768)
function onNarrowResize() {
  narrow.value = window.innerWidth < 1200
  compact.value = window.innerWidth < 1060
  isPhone.value = window.innerWidth <= 768
}

/* 安卓风格的两侧淡出边：内容在边缘渐隐（fading edge），不是压一层灰影。电脑手机同一套 */
const whoMask = computed(() => {
  const l = whoAtStart.value ? 0 : 30
  const r = whoAtEnd.value ? 0 : 30
  if (!l && !r) return {}
  const g = `linear-gradient(90deg, transparent 0, #000 ${l}px, #000 calc(100% - ${r}px), transparent 100%)`
  return { maskImage: g, webkitMaskImage: g }
})
watch(
  () => summary.value.contacts.length,
  () => nextTick(onWhoScroll)
)

const dialogVisible = ref(false)
const editing = ref(null)
const contacts = ref([])
const contactLoading = ref(false)
let contactTimer = null

const TYPE_LABEL = { lend: '借出', collect: '收回', borrow: '借入', repay: '偿还' }

function debtLabel(sub) {
  return TYPE_LABEL[sub] || '借还'
}

/* 借出/借入是钱出去、账上多一笔；收回/偿还反过来，符号写在金额前面对得上账 */
function signOf(sub) {
  return sub === 'lend' || sub === 'borrow' ? '+' : '−'
}

function money(v) {
  return Number(v || 0).toFixed(2)
}

function netText(v) {
  const n = Number(v || 0)
  if (n === 0) return '¥0.00'
  // 负号用与统计页同一个减号（−），别一个页面 − 一个页面 -，并排看会以为是两种写法
  return (n > 0 ? '' : '−') + '¥' + Math.abs(n).toFixed(2)
}

function contactLabel(c) {
  return c.address ? `${c.name} · ${c.address}` : c.name
}

/* 对象候选等到下拉点开才拉，不点就不问后端；同一关键字不重复拉 */
const contactKeyword = ref('')
const listedKeyword = ref(null)
async function searchContacts(kw) {
  contactKeyword.value = kw || ''
  if (contactTimer) clearTimeout(contactTimer)
  contactLoading.value = true
  contactTimer = setTimeout(async () => {
    try {
      contacts.value = await contactOptions(contactKeyword.value, 20)
      listedKeyword.value = contactKeyword.value
    } catch (e) {
      contacts.value = []
    } finally {
      contactLoading.value = false
    }
  }, 220)
}

function onContactDropdown(open) {
  if (!open || listedKeyword.value === contactKeyword.value) return
  searchContacts(contactKeyword.value)
}

/* 汇总（应收/应付/净债权 + 每个对象的余额）和筛出来的流水互不相干：
   换筛选、点某个对象只重查流水，汇总不动 */
async function loadSummary() {
  const seq = ++summarySeq
  const data = await debtSummary()
  if (seq !== summarySeq) return
  summary.value = data
}

async function loadList() {
  const seq = ++listSeq
  loading.value = true
  try {
    const page = await pageDebts({ ...query })
    if (seq !== listSeq) return
    list.value = page.records
    total.value = page.total
  } finally {
    if (seq === listSeq) loading.value = false
  }
}

/* 只有真改了账（新增/编辑/作废/恢复、别的页面改完）才连汇总一起刷。
   汇总与筛选无关，必刷；流水在页码变了时交给 query 的 deep watch，避免同一份流水查两次 */
function refresh() {
  loadSummary()
  if (query.pageNum === 1) loadList()
  else query.pageNum = 1
}

let timer = null
/* 上一次的筛选值。筛选一变就回第一页，免得停在第 3 页换了条件看到一片空白 */
let lastFilter = { keyword: query.keyword, debtSubType: query.debtSubType, contactId: query.contactId, includeVoided: query.includeVoided }
watch(
  () => ({ ...query }),
  () => {
    const snapshot = { keyword: query.keyword, debtSubType: query.debtSubType, contactId: query.contactId, includeVoided: query.includeVoided }
    const filterChanged = Object.keys(snapshot).some((k) => snapshot[k] !== lastFilter[k])
    lastFilter = snapshot
    if (filterChanged && query.pageNum !== 1) {
      // 拨回第一页会再触发一次这个 watch，这里就不重复查了
      query.pageNum = 1
      return
    }
    if (timer) clearTimeout(timer)
    timer = setTimeout(loadList, 260)
  },
  { deep: true }
)

function resetQuery() {
  query.keyword = ''
  query.debtSubType = ''
  query.contactId = null
  query.includeVoided = false
  query.pageNum = 1
}

function goRecords() {
  router.replace('/records')
}

function pickContact(c) {
  const id = c.contactId
  const on = query.contactId === id
  query.contactId = on ? null : id
  if (!on && !contacts.value.some((x) => x.id === id)) {
    /* 点余额条选中的对象可能不在下拉候选里，补一条进去，不然下拉框上会显示成裸 id */
    contacts.value = [
      { id, name: c.contactName || '未指定', address: c.contactAddress || '' },
      ...contacts.value
    ]
    listedKeyword.value = null
  }
  query.pageNum = 1
}

function openEdit(row) {
  editing.value = { ...row }
  dialogVisible.value = true
}

/* 本页改动：刷自己，再把「账变了」告诉别的页面（带上出处，免得自己再接一遍自己的通知） */
function onSaved() {
  refresh()
  window.dispatchEvent(new CustomEvent('gift:records-changed', { detail: { from: 'debts' } }))
}

/* 别的页面改了账：只刷新自己，不再回发事件 */
function onExternalChange(e) {
  if (e && e.detail && e.detail.from === 'debts') return
  refresh()
}

function onVoidedChange() {
  query.pageNum = 1
}

function rowClass({ row }) {
  return row.status === 0 ? 'row-voided' : ''
}

async function onToggleStatus(row, status) {
  const who = row.contactAddress
    ? `${row.contactName || '未指定对象'}（${row.contactAddress}）`
    : row.contactName || '未指定对象'
  const off = status === 0
  await ElMessageBox.confirm(
    off
      ? `确定作废「${who} · ${row.recordDate} · ${debtLabel(row.debtSubType)} ¥${money(row.amount)}」吗？作废后这笔不再算进余额，记录本身仍留着，随时可以恢复。`
      : `确定恢复「${who} · ${row.recordDate} · ${debtLabel(row.debtSubType)} ¥${money(row.amount)}」吗？`,
    off ? '作废借还' : '恢复借还',
    {
      type: 'warning',
      confirmButtonText: off ? '确定作废' : '确定恢复',
      // 作废是破坏性动作，确认键给危险色；恢复不是，保持默认
      confirmButtonClass: off ? 'el-button--danger' : '',
      cancelButtonText: '取消'
    }
  )
  await changeRecordStatus(row.id, status)
  ElMessage.success(off ? '已作废' : '已恢复')
  onSaved()
}

async function onExport() {
  const blob = await exportRecords({ ...query, recordKind: 'debt' })
  saveBlob(blob, '借还记录.xlsx')
  ElMessage.success('已导出')
}

onMounted(() => {
  loadSummary()
  loadList()
  onWhoScroll()
  onNarrowResize()
  window.addEventListener('gift:records-changed', onExternalChange)
  window.addEventListener('resize', onWhoScroll)
  window.addEventListener('resize', onNarrowResize)
})

onUnmounted(() => {
  window.removeEventListener('gift:records-changed', onExternalChange)
  window.removeEventListener('resize', onWhoScroll)
  window.removeEventListener('resize', onNarrowResize)
})
</script>

<style scoped>
.head-ops {
  display: flex;
  gap: 8px;
}

.kind-tabs {
  display: flex;
  gap: 6px;
  padding: 4px;
  margin-bottom: 12px;
  background: var(--brand-soft);
  border-radius: 12px;
  max-width: 260px;
}

.kind-tabs button {
  flex: 1;
  padding: 7px 0;
  border: 0;
  border-radius: 9px;
  background: transparent;
  color: var(--ink-2);
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  transition: background 0.18s, color 0.18s, box-shadow 0.18s;
}

.kind-tabs button.on {
  background: #fff;
  color: var(--brand);
  box-shadow: 0 4px 12px -6px rgba(108, 92, 231, 0.45);
}

/* 三个汇总数：应收、应付、净债权 */
.sum-row {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 12px;
  padding: 16px 18px;
  margin-bottom: 12px;
}

.sum-row .sum {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 12px 14px;
  border-radius: 14px;
  background: var(--panel-soft, #f7f5ff);
}

.sum-row .sum .k {
  font-size: 12.5px;
  color: var(--ink-3);
}

.sum-row .sum .v {
  font-size: 21px;
  font-weight: 700;
  letter-spacing: -0.02em;
}

.sum-row .sum em {
  font-style: normal;
  font-size: 11.5px;
  color: var(--ink-3);
}

.sum-row .in .v {
  color: #1f9d63;
}

.sum-row .out .v {
  color: #e05252;
}

.sum-row .net .v {
  color: var(--brand);
}

.sum-row .net .v.neg {
  color: #e05252;
}

/* 按对象余额 */
.who-panel {
  padding: 12px 14px 14px;
  margin-bottom: 12px;
}

.who-head {
  display: flex;
  align-items: baseline;
  gap: 10px;
  margin-bottom: 8px;
  font-size: 13px;
  color: var(--ink-2);
  font-weight: 600;
}

.who-head em {
  font-style: normal;
  font-weight: 400;
  font-size: 11.5px;
  color: var(--ink-3);
}

/* 按对象余额：横着排一条，滑到头用 30px 边缘淡出提示，跟手机同一套逻辑，不占纵向空间。
   滚动条直接用 Element 的 el-scrollbar：悬停才浮出来，细圆角，不占布局 */
.who-scroll {
  height: auto;
}

.who-scroll :deep(.el-scrollbar__wrap) {
  height: auto;
  overflow-x: auto;
  overflow-y: hidden;
}

.who-scroll :deep(.el-scrollbar__bar.is-horizontal) {
  height: 6px;
  bottom: 0;
}

.who-scroll :deep(.el-scrollbar__thumb) {
  border-radius: 3px;
  background: rgba(144, 147, 153, 0.32);
}

.who-scroll:hover :deep(.el-scrollbar__thumb) {
  background: rgba(144, 147, 153, 0.5);
}

.who-track {
  display: flex;
  gap: 8px;
  width: max-content;
  padding-bottom: 2px;
}

.who-item {
  flex: 0 0 auto;
  width: 214px;
  box-sizing: border-box;
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 8px 10px;
  border: 1px solid var(--line);
  border-radius: 11px;
  background: #fff;
  text-align: left;
  cursor: pointer;
  transition: border-color 0.16s, background 0.16s;
}

.who-item:hover {
  border-color: var(--brand);
}

.who-item.on {
  border-color: var(--brand);
  background: var(--brand-soft);
}

.who-txt {
  display: flex;
  flex-direction: column;
  min-width: 0;
  flex: 1;
}

.who-txt b {
  font-size: 13px;
  color: var(--ink-1);
  font-weight: 600;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.who-txt em {
  font-style: normal;
  font-size: 11px;
  color: var(--ink-3);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.who-net {
  font-size: 13.5px;
  font-weight: 600;
  white-space: nowrap;
}

.who-net.in {
  color: #1f9d63;
}

.who-net.out {
  color: #e05252;
}

.who-item.zero .who-net {
  color: var(--ink-3);
  font-weight: 400;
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

.filters .kw {
  width: 232px;
}

.filters .sel {
  width: 120px;
}

.filters .sel.wide {
  width: 150px;
}

.show-void {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12.5px;
  color: var(--ink-3);
  cursor: pointer;
}

.reset {
  margin-left: auto;
}

/* 类型标签：形状跟往来记录页那排「现金/烟酒」标签一致，只按借还的四种类型上色 */
.dtype {
  display: inline-block;
  padding: 1px 8px;
  border-radius: 6px;
  font-size: 12px;
  background: #f1eefe;
  color: #6c5ce7;
}

.dtype.collect {
  background: #e8f8ef;
  color: #1f9d63;
}

.dtype.borrow {
  background: #fff1e6;
  color: #d9822b;
}

.dtype.repay {
  background: #e8f1fb;
  color: #2a72c4;
}

.amount.lend,
.amount.collect,
.amount.borrow,
.amount.repay {
  font-size: 14px;
  font-weight: 650;
}

.amount.lend {
  color: #6c5ce7;
}

.amount.collect {
  color: #1f9d63;
}

.amount.borrow {
  color: #d9822b;
}

.amount.repay {
  color: #2a72c4;
}

/* 窄屏用卡片，宽屏用表格 */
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

.m-item.voided {
  opacity: 0.55;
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

@media (max-width: 768px) {
  /* 这段说明在手机上会把标题挤成四行，收起来 */
  .page-sub {
    display: none;
  }

  /* 顶部每块之间的间隙也收一档，把纵向空间让给流水 */
  .app-sticky .page-head {
    margin-bottom: 8px;
  }

  .kind-tabs {
    margin-bottom: 8px;
  }

  .sum-row,
  .who-panel,
  .filters {
    margin-bottom: 8px;
  }

  .sum-row .k-sub {
    display: none;
  }

  /* 手机上汇总挤成一行三块，字号收一点；一屏要留给流水，纵向能省就省 */
  .sum-row {
    gap: 8px;
    padding: 8px 10px;
  }

  .sum-row .sum {
    gap: 1px;
    padding: 7px 9px 7px;
  }

  .sum-row .sum .v {
    font-size: 15.5px;
  }

  .sum-row .sum .k {
    font-size: 11px;
  }

  /* 「3 人」「整体是我欠人」这类辅助说明在手机上藏掉，金额本身已经够看 */
  .sum-row .sum em {
    display: none;
  }

  /* 手机上再压一层：挂片收成胶囊，宽度跟着内容走，滚动条藏掉 */
  .who-scroll :deep(.el-scrollbar__bar) {
    display: none;
  }

  /* 手机上一屏只放得下两张卡，改成紧凑挂片：姓名 + 净额，点一下就筛 */
  .who-panel {
    position: relative;
    padding: 8px 10px 9px;
  }

  /* 边缘淡出走容器 mask（见 whoMask），这里不再叠阴影 */

  .who-head {
    margin-bottom: 5px;
    font-size: 11px;
  }

  .who-head em {
    display: none;
  }

  /* 手机上手指滑，按卡片吸附一格一格停；电脑上不吸附，滚动条要能一点点走 */
  .who-scroll :deep(.el-scrollbar__wrap) {
    scroll-snap-type: x proximity;
  }

  .who-item {
    flex: 0 0 auto;
    width: auto;
    min-width: 0;
    gap: 6px;
    padding: 5px 9px;
    border-radius: 999px;
    scroll-snap-align: start;
  }

  .who-item .avatar-sm {
    width: 20px;
    height: 20px;
    font-size: 10.5px;
  }

  .who-txt em {
    display: none;
  }

  .who-txt b {
    font-size: 12.5px;
  }

  .who-net {
    font-size: 12.5px;
  }

  .filters {
    gap: 6px;
    padding: 10px;
  }

  .filters .kw {
    width: 100%;
  }

  /* 手机上压成两行：搜索一行，类型 + 对象 + 开关 + 重置挤一行 */
  .filters .sel {
    width: calc(31% - 6px);
  }

  .filters .sel.wide {
    width: calc(31% - 6px);
  }

  .show-void {
    order: 3;
    margin-left: auto;
    gap: 3px;
    font-size: 10.5px;
  }

  .reset {
    order: 4;
    margin-left: 0;
    height: 20px;
    padding: 0 4px;
    font-size: 11px;
  }

  /* 页面本身不滚，滚动只发生在流水列表里 */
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

  .list-panel {
    flex: 1;
    min-height: 0;
    overflow-y: auto;
    overscroll-behavior: contain;
    -webkit-overflow-scrolling: touch;
    scrollbar-width: none;
    /* 悬浮底栏压在列表上，留出它的高度，滚到底最后一笔才不会被盖住 */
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

  .pager-row {
    flex: none;
    padding: 8px 12px calc(82px + env(safe-area-inset-bottom));
    border-top: 1px solid var(--line-2);
    background: var(--bg);
  }

  .pager-row .total-hint {
    display: none;
  }
}

/* 对象姓名/地址、作废态这些和记录页一套观感，直接沿用同一组类 */
.date-cell {
  color: var(--ink-2);
}

.person {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}

.avatar-sm {
  position: relative;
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

.who {
  display: inline-flex;
  flex-direction: column;
  min-width: 0;
  line-height: 1.3;
}

.who .nm-row {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}

.who .nm {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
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

.void-badge {
  flex: none;
  font-style: normal;
  font-size: 11px;
  padding: 1px 6px;
  border-radius: 999px;
  color: #6b7280;
  background: #e9ecf2;
}

.muted {
  color: var(--ink-3);
}

.sub-text {
  display: block;
  color: var(--ink-3);
  font-size: 13px;
  /* 备注只占一行：换行会把整张表撑高，翻页时列表跟着跳 */
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* 电脑端：整页不滚，滚动条长在表格上——表头钉在顶上，页码留在下面不动；
   表格也照着 Element 的调子配细滚动条 */
@media (min-width: 769px) {
  .page-fill {
    display: flex;
    flex-direction: column;
    flex: 1;
    min-height: 0;
  }

  .list-panel {
    flex: 1;
    min-height: 0;
    overflow-y: auto;
    overscroll-behavior: contain;
    /* 顶上不留缝：留了缝，行会从钉住的表头上面钻出来 */
    padding: 0 16px 14px;
    /* 不要写 scrollbar-width / scrollbar-color：Chromium 认了标准属性就会丢掉
       下面的 ::-webkit-scrollbar 自定义，回退成带上下箭头的系统滚动条 */
  }

  /* 表格本身是 overflow:hidden 的，会把 sticky 关在里面，放开 */
  .list-panel :deep(.el-table) {
    overflow: visible;
  }

  .list-panel :deep(.el-table__header-wrapper) {
    position: sticky;
    top: 0;
    z-index: 3;
    background: #faf9ff;
    /* 行滚到表头底下时用一条细线分开，不然会糊在一起 */
    box-shadow: inset 0 -1px 0 var(--line);
  }

  .list-panel :deep(.el-table__header-wrapper th) {
    background: #faf9ff;
  }

  .list-panel::-webkit-scrollbar {
    width: 10px;
    height: 10px;
  }

  .list-panel::-webkit-scrollbar-track {
    background: transparent;
  }

  .list-panel::-webkit-scrollbar-thumb {
    background: rgba(144, 147, 153, 0.32);
    border: 3px solid transparent;
    border-radius: 8px;
    background-clip: content-box;
  }

  .list-panel:hover::-webkit-scrollbar-thumb {
    background: rgba(144, 147, 153, 0.5);
    border: 3px solid transparent;
    background-clip: content-box;
  }
}

/* 翻页时列表淡淡变浅，不铺白底遮罩，免得整块闪一下 */
.list-panel :deep(.el-table__body-wrapper) {
  transition: opacity 0.12s ease;
}

.list-panel.loading :deep(.el-table__body-wrapper) {
  opacity: 0.45;
}

:deep(.row-voided) {
  color: var(--muted, #7b8494);
}

:deep(.row-voided) td {
  background: #f8f9fb;
}

:deep(.row-voided) .amount {
  text-decoration: line-through;
  text-decoration-thickness: 1px;
  opacity: 0.7;
}

:deep(.row-voided) .avatar-sm,
:deep(.row-voided) .who {
  opacity: 0.7;
}
</style>
