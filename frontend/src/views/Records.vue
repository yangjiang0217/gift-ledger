<template>
  <div class="page page-fill fill-list">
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
        <el-button @click="rangeVisible = true">{{ isPhone ? '核对' : '区间核对' }}</el-button>
        <el-button @click="onExport">{{ isPhone ? '导出' : '导出 Excel' }}</el-button>
        <el-button v-if="writable" @click="importVisible = true">{{ isPhone ? '导入' : '导入 Excel' }}</el-button>
      </div>
    </div>

    <!-- 人情和借还是两套账，顶部一个开关就能来回切 -->
    <div class="kind-tabs">
      <button type="button" class="on">人情往来</button>
      <button type="button" @click="goDebts">借还</button>
    </div>

    <div class="panel filters">
      <el-input autocomplete="off"
        v-model="query.keyword"
        class="kw"
        placeholder="搜对象、地址、事由"
        maxlength="50"
        clearable
        :prefix-icon="Search"
      />
      <div class="adv">
        <!-- 手机上这排要和「显示已作废」「重置」并排，占位文案收短，不然被省略成「全部…」看不出是什么 -->
        <el-select v-model="query.direction" class="sel" :placeholder="isPhone ? '方向' : '全部方向'" clearable>
          <el-option label="收到" value="收到" />
          <el-option label="送出" value="送出" />
        </el-select>
        <el-select
          v-model="query.contactId"
          class="sel wide"
          :placeholder="isPhone ? '对象' : '全部对象'"
          clearable
          filterable
          remote
          :remote-method="searchContacts"
          :loading="contactLoading"
          @visible-change="onContactDropdown"
        >
          <el-option
            v-for="c in contacts"
            :key="c.id"
            :label="contactLabel(c)"
            :value="c.id"
          />
        </el-select>
      </div>
      <label class="show-void">
        <el-switch v-model="query.includeVoided" size="small" @change="onVoidedChange" />
        <span>显示已作废</span>
      </label>
      <el-button text class="reset" @click="resetQuery">重置</el-button>
    </div>
    </div>

    <div ref="listRef" class="panel list-panel" :class="{ loading, 'no-pager': total <= query.pageSize }">
      <el-table
        v-if="list.length || loading"
        :data="list"
        row-key="id"
        class="record-table desk-table"
        :row-class-name="rowClass"
      >
        <el-table-column prop="recordDate" label="日期" width="118">
          <template #default="{ row }">
            <span class="num date-cell">{{ row.recordDate }}</span>
          </template>
        </el-table-column>

        <el-table-column label="往来对象" :min-width="compact ? 148 : 166">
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

        <el-table-column label="方向" width="88">
          <template #default="{ row }">
            <span class="dir" :class="row.direction === '收到' ? 'in' : 'out'">
              <span class="dot"></span>{{ row.direction }}
            </span>
          </template>
        </el-table-column>

        <el-table-column prop="reason" label="事由" :min-width="compact ? 78 : 88">
          <template #default="{ row }">
            <span class="reason">{{ row.reason || '—' }}</span>
          </template>
        </el-table-column>

        <el-table-column v-if="!compact" prop="giftCategory" label="类型" min-width="86">
          <template #default="{ row }">
            <span v-if="row.giftCategory" class="kind">{{ row.giftCategory }}</span>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>

        <el-table-column label="金额" :width="compact ? 108 : 118" align="right">
          <template #default="{ row }">
            <span class="amount num" :class="row.direction === '收到' ? 'in' : 'out'">
              {{ row.amount != null ? '¥' + Number(row.amount).toFixed(2) : '—' }}
            </span>
          </template>
        </el-table-column>

        <el-table-column v-if="!narrow" label="明细" min-width="92" class-name="hide-sm">
          <template #default="{ row }">
            <span class="sub-text" :title="row.giftContent || ''">{{ row.giftContent || '—' }}</span>
          </template>
        </el-table-column>

        <el-table-column v-if="!narrow" label="备注" min-width="88" class-name="hide-sm">
          <template #default="{ row }">
            <span class="sub-text" :title="row.remark || ''">{{ row.remark || '—' }}</span>
          </template>
        </el-table-column>

        <el-table-column v-if="writable" label="操作" width="116" align="right">
          <template #default="{ row }">
            <el-button
              v-if="row.status === 0"
              link
              type="success"
              @click="onToggleStatus(row, 1)"
            >
              恢复
            </el-button>
            <template v-else>
              <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
              <el-button link type="danger" @click="onToggleStatus(row, 0)">作废</el-button>
            </template>
          </template>
        </el-table-column>
      </el-table>

      <!-- 窄屏列表：表格列太多，手机上改用两行卡片 -->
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
            <el-button
              v-if="row.status === 0"
              link
              type="success"
              size="small"
              @click="onToggleStatus(row, 1)"
            >
              恢复
            </el-button>
            <template v-else>
              <el-button link type="primary" size="small" @click="openEdit(row)">编辑</el-button>
              <el-button link type="danger" size="small" @click="onToggleStatus(row, 0)">作废</el-button>
            </template>
          </div>
        </article>
      </div>

      <el-empty v-if="!loading && !list.length" :image-size="76" description="还没有符合条件的记录，换个筛选试试 ✨">
        <p v-if="writable" class="empty-hint">{{ isPhone ? '记一笔在底部中间，随时都能点' : '「＋ 记一笔」在右上角，随时都能点' }}</p>
        <el-button v-else text @click="resetQuery">清空筛选条件</el-button>
      </el-empty>
    </div>

    <!-- 分页钉在列表外：手机上列表自己滚，页码不跟着滚走 -->
    <div v-if="total > query.pageSize" class="pager-row">
      <span class="total-hint">第 {{ query.pageNum }} 页</span>
      <ListPager
        v-model:page-num="query.pageNum"
        v-model:page-size="query.pageSize"
        :page-sizes="[10, 20, 50]"
        :total="total"
      />
    </div>

    <!-- 关掉就整块卸掉：el-dialog 关后会留一层透明遮罩在页面上，挡住后面的点击 -->
    <RecordDialog
      v-if="dialogVisible"
      v-model="dialogVisible"
      :record="editing"
      :default-contact-id="query.contactId"
      @saved="onSaved"
    />

    <!-- 拿纸本核对：按当前筛选条件编号，看“第几条到第几条”的小计 -->
    <RecordRangeCheck
      v-model="rangeVisible"
      :filter="{
        keyword: query.keyword,
        direction: query.direction,
        contactId: query.contactId,
        recordKind: query.recordKind
      }"
    />

    <!-- 导入 Excel：一行一笔，后端按手工录入的方式逐条建档记账 -->
    <RecordImportDialog v-if="importVisible" v-model="importVisible" @imported="onImported" />
  </div>
</template>

<script setup>
import { computed, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Search } from '@element-plus/icons-vue'
import { pageRecords, changeRecordStatus } from '../api/record'
import { contactOptions, getContact } from '../api/contact'
import { exportRecords, saveBlob } from '../api/backup'
/* 记账弹窗抽成公共组件：记录页用，手机中间按钮也用它，随时能记 */
import RecordDialog from '../components/RecordDialog.vue'
import RecordRangeCheck from '../components/RecordRangeCheck.vue'
import RecordImportDialog from '../components/RecordImportDialog.vue'
/* 分页：桌面上是完整页码，手机上收成上一页/下一页，见组件内说明 */
import ListPager from '../components/ListPager.vue'

const route = useRoute()
const router = useRouter()
const user = JSON.parse(localStorage.getItem('user') || '{}')
const writable = computed(() => user.role !== 'viewer')

const list = ref([])
/* 手机上列表自己滚，翻页要能把它拨回顶部 */
const listRef = ref(null)

/* 桌面窗口窄于 1270 时先收掉明细/备注，保证「操作」列始终露得出来 */
const narrow = ref(window.innerWidth < 1270)
/* 再窄一点（约 1060 以下）连「类型」也收掉：六列最小宽度合计会顶破可视区，操作列就被挤到横向滚动里 */
const compact = ref(window.innerWidth < 1060)
/* 手机上页头三个按钮文案收短，电脑端保持「区间核对 / 导出 Excel / 导入 Excel」 */
const isPhone = ref(window.innerWidth <= 768)
function onResize() {
  narrow.value = window.innerWidth < 1270
  compact.value = window.innerWidth < 1060
  isPhone.value = window.innerWidth <= 768
}
const contacts = ref([])
const loading = ref(false)
const total = ref(0)
const query = reactive({
  pageNum: 1,
  pageSize: 20,
  keyword: '',
  direction: '',
  contactId: null,
  // 这一页只管人情往来，借还在自己的页面
  recordKind: 'gift',
  // 记录不删除只作废，默认只看正常的
  includeVoided: false
})
const dialogVisible = ref(false)
const rangeVisible = ref(false)

/* 导入 Excel：一行一笔往来，导完列表、对象下拉和统计都要跟着变 */
const importVisible = ref(false)
const editing = ref(null)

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
/* 列表请求序号：只认最后一次发出去的结果 */
let loadSeq = 0

/* 对象上千个时不能一次拉全量，输入关键字（姓名或地址）再远程检索 */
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

/* 筛选对象的下拉点开才去拉候选，不点就不问后端；同一次打开不重复拉 */
const listedKeyword = ref(null)
function onContactDropdown(open) {
  if (!open || listedKeyword.value === contactKeyword.value) return
  searchContacts(contactKeyword.value)
}

async function load() {
  /* 筛选改得快时会有多个请求在飞，晚发先回会把列表刷回上一次的筛选结果；
     给每次请求编号，回包对不上就丢弃 */
  const seq = ++loadSeq
  loading.value = true
  try {
    const data = await pageRecords({ ...query })
    if (seq !== loadSeq) return
    list.value = data.records
    total.value = data.total
  } finally {
    if (seq === loadSeq) loading.value = false
  }
}

/* 条件一改就查，不用每次都点查询按钮；分页改动同样走这里 */
let timer = null
/* 上一次的筛选值。筛选一变就回第一页：停在第 5 页换了条件，那一页可能整页空白，
   看着像「没有数据」，其实是不在那一页 */
let lastFilter = { keyword: query.keyword, direction: query.direction, contactId: query.contactId, includeVoided: query.includeVoided }
watch(
  () => ({ ...query }),
  () => {
    const snapshot = { keyword: query.keyword, direction: query.direction, contactId: query.contactId, includeVoided: query.includeVoided }
    const filterChanged = Object.keys(snapshot).some((k) => snapshot[k] !== lastFilter[k])
    lastFilter = snapshot
    if (filterChanged && query.pageNum !== 1) {
      // 拨回第一页会再触发一次这个 watch，这里就不重复查了
      query.pageNum = 1
      return
    }
    if (timer) clearTimeout(timer)
    timer = setTimeout(load, 260)
  },
  { deep: true }
)

/* 翻页后回到列表顶部，否则新一页一打开就停在中间 */
watch(
  () => query.pageNum,
  () => {
    if (listRef.value) listRef.value.scrollTop = 0
  }
)

function resetQuery() {
  query.keyword = ''
  query.direction = ''
  query.contactId = null
  query.includeVoided = false
  query.pageNum = 1
  // 从对象页/统计页带地址栏参数进来的，重置时把参数一起去掉：否则刷新一下又按那个人筛回来，看着像重置没生效
  if (route.query.contactId) router.replace({ path: '/records' })
}

function goDebts() {
  router.replace('/debts')
}

function openEdit(row) {
  editing.value = { ...row }
  dialogVisible.value = true
}

/* 保存成功后统一刷列表；从别处记的一笔也走这里（见 onMounted 的事件监听）
   页码变了就交给 query 的 deep watch 带一次查询，别再自己查一遍，免得同一份列表请求两次 */
function reloadFromFirstPage() {
  if (query.pageNum === 1) load()
  else query.pageNum = 1
}

function onSaved() {
  reloadFromFirstPage()
}

/* 作废的行整行弱化，一眼能看出是废掉的账 */
function rowClass({ row }) {
  return row.status === 0 ? 'row-voided' : ''
}

/* 列表由 query 的 deep watch 自动刷新，这里只把页码拨回第一页，避免重复请求 */
function onVoidedChange() {
  query.pageNum = 1
}

/* 记录不物理删除：日志里引用了这一笔的对象、事由与金额，删掉就悬空；作废后从统计与导出里去掉，可恢复 */
async function onToggleStatus(row, status) {
  const who = row.contactAddress ? `${row.contactName || '未指定对象'}（${row.contactAddress}）` : row.contactName || '未指定对象'
  const off = status === 0
  await ElMessageBox.confirm(
    off
      ? `确定作废「${who} · ${row.recordDate} · ${row.reason || '未填事由'}」这条记录吗？作废后不计入统计、也不会导出，记录本身仍留着，随时可以恢复。`
      : `确定恢复「${who} · ${row.recordDate} · ${row.reason || '未填事由'}」吗？恢复后重新计入统计与导出。`,
    off ? '作废记录' : '恢复记录',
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
  load()
  window.dispatchEvent(new Event('gift:records-changed'))
}

async function onExport() {
  const blob = await exportRecords({ ...query })
  saveBlob(blob, '人情记录.xlsx')
  // 作废的账后端一律不进导出文件，勾了「显示已作废」时得说清楚，免得对着页数核对差一条
  ElMessage.success(query.includeVoided ? '已导出（已作废的记录不进导出文件）' : '已导出')
}

/* 导完一批：回到第一页看新数据；对象和记录都可能变了，顺手通知别处刷新 */
function onImported() {
  reloadFromFirstPage()
  window.dispatchEvent(new Event('gift:records-changed'))
}

/* 统计页「查看 TA 的全部往来」、对象页点某个人，都从地址栏带对象进来 */
function applyContactFromRoute() {
  const id = Number(route.query.contactId || 0)
  if (!id || query.contactId === id) return false
  query.contactId = id
  query.pageNum = 1
  // 对象可能上千，下拉里未必有这一位，缺了就单独取一次，好把姓名地址显示出来
  if (!contacts.value.some((c) => c.id === id)) {
    getContact(id)
      .then((c) => {
        if (c && !contacts.value.some((x) => x.id === c.id)) contacts.value = [c, ...contacts.value]
      })
      .catch(() => {})
  }
  return true
}

watch(
  () => route.query.contactId,
  () => {
    if (applyContactFromRoute()) load()
  }
)

onMounted(() => {
  applyContactFromRoute()
  load()
  onResize()
  window.addEventListener('resize', onResize)
  // 手机中间按钮在别的页面记完一笔，这里要跟着刷新
  window.addEventListener('gift:records-changed', onSaved)
})

onUnmounted(() => {
  window.removeEventListener('resize', onResize)
  window.removeEventListener('gift:records-changed', onSaved)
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

/* 列表：电脑端整页不滚，滚动条长在表格上——表头钉住，页码留在下面不动；
   表格照着 Element 的调子配细滚动条 */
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
    /* 顶上不留缝，否则行会从钉住的表头上面钻出来 */
    padding: 0 16px 14px;
    /* 不要写 scrollbar-width / scrollbar-color：Chromium 认了标准属性就会丢掉
       下面的 ::-webkit-scrollbar 自定义，回退成带上下箭头的系统滚动条 */
  }

  .list-panel :deep(.el-table) {
    overflow: visible;
  }

  .list-panel :deep(.el-table__header-wrapper) {
    position: sticky;
    top: 0;
    z-index: 3;
    background: #faf9ff;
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

/* 姓名 + 地址：同名对象靠地址区分 */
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
  display: block;
  color: var(--ink-3);
  font-size: 13px;
  /* 只占一行：明细/备注一换行，整张表就比别的页高一截，翻页会上下跳 */
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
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

.amount-wrap {
  width: 100%;
}

.quick-amounts .chip.ghost {
  color: var(--ink-3);
}

.quick-amounts .chip.ghost.on {
  border-color: var(--brand);
  background: var(--brand-soft);
  color: var(--brand);
}

.quick-amounts {
  display: flex;
  gap: 6px;
  margin-top: 8px;
}

/* 手机 */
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
  .app-sticky .empty-hint {
  margin: 0 0 10px;
  font-size: 12.5px;
  color: var(--ink-3);
}

.page-head {
    margin-bottom: 8px;
  }
  .app-sticky .page-title {
    font-size: 21px;
    background: linear-gradient(120deg, #4a2ed6, #7b5cff 55%, #2ee6c8);
    -webkit-background-clip: text;
    background-clip: text;
    color: transparent;
  }
  /* 按钮文案收短后，标题和三个按钮又能并回同一行 */
  .page-head {
    flex-direction: row;
    align-items: flex-start;
    flex-wrap: nowrap;
    gap: 8px;
  }

  .page-head .page-title {
    white-space: nowrap;
  }

  .head-ops {
    flex: none;
    flex-wrap: nowrap;
    gap: 6px;
    margin-left: auto;
  }

  .head-ops :deep(.el-button) {
    margin-left: 0;
    padding: 6px 10px;
    font-size: 12.5px;
  }
  .filters {
    flex-wrap: wrap;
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
  /* 手机上“显示已作废”单独占一行靠右，别和两个下拉挤成一排 */
  .show-void {
    order: 3;
    margin-left: auto;
  }
  .reset {
    order: 4;
    flex: none;
    margin: 0;
    padding: 0 2px;
  }
  .list-panel {
    flex: 1;
    min-height: 0;
    overflow-y: auto;
    /* 换页时列表整块换掉，别让浏览器的滚动锚定把位置又拽回来 */
    overflow-anchor: none;
    overscroll-behavior: contain;
    -webkit-overflow-scrolling: touch;
    scrollbar-width: none;
    padding: 2px 12px 10px;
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
    flex: none;
    /* 下面留的是悬浮底栏的高度，多留一分就白白把翻页条推远 */
    padding: 8px 12px calc(82px + env(safe-area-inset-bottom));
    border-top: 1px solid var(--line-2);
    background: var(--bg);
  }

  /* 条数不到一页时没有翻页条，底栏那一截留白就没人给了，列表会一直铺到底、
     最后几条被底栏压住；这时改由列表自己让出底栏的高度 */
  .list-panel.no-pager {
    padding-bottom: calc(82px + env(safe-area-inset-bottom));
  }
  .pager-row .total-hint {
    display: none;
  }
}

/* 作废记录：整行灰下去 + 角标，和“已停用对象”一套观感 */
.show-void {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12.5px;
  color: var(--muted, #7b8494);
  white-space: nowrap;
  cursor: pointer;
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

.m-item.voided {
  opacity: 0.62;
}

.m-item.voided .amount {
  text-decoration: line-through;
  text-decoration-thickness: 1px;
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
