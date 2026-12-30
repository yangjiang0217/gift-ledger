<template>
  <div class="page page-fill fill-list">
    <div class="app-sticky">
      <div class="page-head">
      <div>
        <h2 class="page-title">操作日志</h2>
        <p class="page-sub">谁在什么时候做了什么、成没成功，都留在这里，只有管理员能看<span v-if="total" class="cnt"> · 共 {{ total }} 条</span></p>
      </div>
        <el-button class="refresh-btn" :loading="loading" @click="load">刷新</el-button>
      </div>

      <div class="panel filters">
      <el-select v-model="query.action" placeholder="全部操作" clearable class="f-action" @change="reload">
        <el-option v-for="a in actionOptions" :key="a.value" :label="a.label" :value="a.value" />
      </el-select>
      <el-input autocomplete="off"
        v-model="query.keyword"
        :placeholder="isPhone ? '搜姓名/账号/详情' : '搜姓名、账号、详情'"
        maxlength="50"
        clearable
        class="f-key"
        @keyup.enter="reload"
        @clear="reload"
      />
      <span class="f-date">
        <el-date-picker
          v-model="dateRange"
          type="daterange"
          unlink-panels
          range-separator="至"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          value-format="YYYY-MM-DD"
          style="width: 100%"
          @change="reload"
        />
      </span>
        <el-button type="primary" @click="reload">查询</el-button>
      </div>
    </div>

    <div class="panel log-panel" :class="{ loading }">
      <div v-if="!list.length && !loading" class="empty">
        {{ hasFilter ? '没有符合条件的记录，换个条件试试' : '还没有操作记录，从现在起每一步都会留痕' }}
      </div>

      <div v-for="row in list" :key="row.id" class="log-row" :class="{ failed: row.result === 0 }">
        <div class="log-time">
          <span class="t">{{ timeText(row.createdAt) }}</span>
          <span class="d">{{ dateText(row.createdAt) }}</span>
        </div>
        <div class="log-body">
          <div class="log-top">
            <span class="act" :class="actionTone(row.action)">{{ actionText(row.action) }}</span>
            <span class="who">{{ row.realName || row.username || '系统' }}</span>
            <span v-if="row.username && row.realName" class="acc num">{{ row.username }}</span>
            <span v-if="row.result === 0" class="fail-tag">失败</span>
          </div>
          <p class="detail">{{ row.detail || '—' }}</p>
        </div>
        <span v-if="row.ip" class="log-ip num">{{ row.ip }}</span>
      </div>
    </div>

    <div v-if="list.length" class="pager-row">
      <ListPager
        v-model:page-num="query.pageNum"
        v-model:page-size="query.pageSize"
        :page-sizes="[20, 50, 100]"
        :total="total"
        @current-change="load"
        @size-change="reload"
      />
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, onUnmounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { listLogs } from '../api/log'
/* 分页：桌面上是完整页码，手机上收成上一页/下一页，见组件内说明 */
import ListPager from '../components/ListPager.vue'

const loading = ref(false)
let loadSeq = 0
const list = ref([])
const total = ref(0)
const dateRange = ref([])
/* 手机上搜索框和操作下拉并排，宽度只够放短提示；电脑端保留完整说法 */
const isPhone = ref(window.innerWidth <= 768)
function onResize() {
  isPhone.value = window.innerWidth <= 768
}

const query = reactive({
  pageNum: 1,
  pageSize: 20,
  keyword: '',
  action: ''
})

/* 日志里可能出现过的动作，用来给每行打标签（历史库里还有删除留下的旧日志） */
const ACTION_LABELS = [
  { value: 'AUTH_LOGIN', label: '登录成功' },
  { value: 'AUTH_LOGIN_FAIL', label: '登录失败' },
  { value: 'RECORD_CREATE', label: '新增往来' },
  { value: 'RECORD_UPDATE', label: '修改往来' },
  { value: 'RECORD_VOID', label: '作废往来' },
  { value: 'RECORD_RESTORE', label: '恢复往来' },
  { value: 'RECORD_DELETE', label: '删除往来（旧）' },
  { value: 'RECORD_EXPORT', label: '导出往来' },
  { value: 'RECORD_IMPORT', label: '导入往来' },
  { value: 'CONTACT_CREATE', label: '新增对象' },
  { value: 'CONTACT_UPDATE', label: '修改对象' },
  { value: 'CONTACT_DISABLE', label: '停用对象' },
  { value: 'CONTACT_ENABLE', label: '启用对象' },
  { value: 'USER_CREATE', label: '新增账号' },
  { value: 'USER_UPDATE', label: '修改账号' },
  { value: 'USER_DISABLE', label: '停用账号' },
  { value: 'USER_ENABLE', label: '启用账号' },
  { value: 'USER_RESET_PASSWORD', label: '重置密码' },
  { value: 'PROFILE_UPDATE', label: '改个人信息' },
  { value: 'PASSWORD_CHANGE', label: '改本人密码' },
  { value: 'BACKUP_DOWNLOAD', label: '下载备份' },
  { value: 'SYSTEM_NOTE', label: '系统说明' }
]

/* 筛选里不再给「删除往来」：往来现在只作废、不删除，这条留着只会误导；
   旧日志照样能按标签显示 */
const actionOptions = ACTION_LABELS.filter((a) => a.value !== 'RECORD_DELETE')

/* 空列表分两种：本来就没有日志，还是筛选没命中。文案要分开，不然筛到空会以为日志被清了 */
const hasFilter = computed(() =>
  !!(String(query.keyword || '').trim() || query.action || (dateRange.value && dateRange.value.length))
)

const actionText = (code) => ACTION_LABELS.find((a) => a.value === code)?.label || code || '操作'

/* 动作用颜色分组，扫一眼就知道是哪一类 */
function actionTone(code) {
  if (!code) return 'tone-other'
  if (code === 'AUTH_LOGIN_FAIL') return 'tone-bad'
  if (code === 'AUTH_LOGIN') return 'tone-ok'
  if (code.startsWith('RECORD')) return 'tone-record'
  if (code.startsWith('CONTACT')) return 'tone-contact'
  if (code.startsWith('USER')) return 'tone-user'
  if (code === 'BACKUP_DOWNLOAD') return 'tone-backup'
  return 'tone-other'
}

function pad(n) {
  return String(n).padStart(2, '0')
}

function parseTime(text) {
  if (!text) return null
  // 后端返回 ISO 风格字符串，兼容 "2026-12-25T09:30:00" 与 "2026-12-25 09:30:00"
  const d = new Date(String(text).replace(' ', 'T'))
  return Number.isNaN(d.getTime()) ? null : d
}

function dateText(text) {
  const d = parseTime(text)
  if (!d) return text || ''
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
}

function timeText(text) {
  const d = parseTime(text)
  if (!d) return ''
  return `${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`
}

async function load() {
  /* 连点查询或快速改条件时会并发请求，晚发先回会让列表显示上一组条件的结果 */
  const seq = ++loadSeq
  loading.value = true
  try {
    const params = { ...query }
    if (dateRange.value && dateRange.value.length === 2) {
      params.startDate = dateRange.value[0]
      params.endDate = dateRange.value[1]
    }
    const data = await listLogs(params)
    if (seq !== loadSeq) return
    list.value = data.records || []
    total.value = data.total || 0
  } catch (e) {
    // 请求层已经统一弹过原因了，这里再弹一条只会和它叠成两条
  } finally {
    if (seq === loadSeq) loading.value = false
  }
}

function reload() {
  query.pageNum = 1
  load()
}

onMounted(() => {
  load()
  window.addEventListener('resize', onResize)
})
onUnmounted(() => window.removeEventListener('resize', onResize))
</script>

<style scoped>
.filters {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  padding: 12px 14px;
  margin-bottom: 14px;
}

/* 总数跟在说明后面，别和说明的文字混成一片 */
.page-sub .cnt {
  color: var(--ink-2);
  font-weight: 600;
}

.f-action {
  width: 150px;
}

.f-key {
  flex: 1;
  min-width: 200px;
}

.f-date {
  flex: none;
  width: 260px;
  display: block;
}

.log-panel {
  padding: 6px 16px 12px;
}

.empty {
  padding: 40px 0;
  text-align: center;
  font-size: 13px;
  color: var(--ink-3);
}

.log-row {
  display: flex;
  align-items: flex-start;
  gap: 14px;
  padding: 12px 2px;
  transition: opacity 0.12s ease;
}

/* 分隔线只用 inset 阴影，不占布局高度；也不用 :last-of-type 去尾巴，
   否则加载遮罩一插进来它会重新命中，整块高度会跟着跳 1px */
.log-row + .log-row {
  box-shadow: inset 0 1px 0 rgba(120, 110, 190, 0.08);
}

/* 翻页时列表淡淡变浅，不盖白底遮罩，避免闪一下 */
.log-panel.loading .log-row {
  opacity: 0.45;
}

.log-row.failed .detail {
  color: #d5544b;
}

.log-time {
  flex: none;
  width: 74px;
  display: flex;
  flex-direction: column;
  line-height: 1.35;
}

.log-time .t {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--ink-1);
  font-variant-numeric: tabular-nums;
}

.log-time .d {
  font-size: 11.5px;
  color: var(--ink-3);
  font-variant-numeric: tabular-nums;
}

.log-body {
  flex: 1;
  min-width: 0;
}

.log-top {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.act {
  flex: none;
  font-size: 12px;
  font-weight: 600;
  padding: 2px 8px;
  border-radius: 7px;
}

.tone-ok {
  color: #0f9d7a;
  background: rgba(46, 230, 200, 0.16);
}

.tone-bad {
  color: #d5544b;
  background: rgba(255, 122, 89, 0.16);
}

.tone-record {
  color: #5b4bd6;
  background: rgba(108, 92, 231, 0.14);
}

.tone-contact {
  color: #0b7f8c;
  background: rgba(46, 214, 230, 0.16);
}

.tone-user {
  color: #a8620d;
  background: rgba(255, 176, 74, 0.18);
}

.tone-backup {
  color: #8a3fb0;
  background: rgba(178, 108, 255, 0.16);
}

.tone-other {
  color: #6b658f;
  background: rgba(155, 150, 184, 0.16);
}

.who {
  font-size: 13px;
  font-weight: 600;
  color: var(--ink-1);
}

.acc {
  font-size: 11.5px;
  color: var(--ink-3);
}

.fail-tag {
  font-size: 11.5px;
  color: #d5544b;
  border: 1px solid rgba(213, 84, 75, 0.4);
  border-radius: 6px;
  padding: 0 6px;
}

.detail {
  margin: 4px 0 0;
  font-size: 13px;
  color: var(--ink-2);
  line-height: 1.5;
  word-break: break-all;
}

.log-ip {
  flex: none;
  font-size: 11.5px;
  color: var(--ink-3);
  padding-top: 2px;
}

.pager-row {
  display: flex;
  justify-content: flex-end;
  padding: 12px 0 2px;
}

/* 刷新按钮一点就转圈：转圈图标会挤进来把按钮撑宽，回来又缩回去，看着一跳。
   给它定个宽度，转不转都一样宽 */
.refresh-btn {
  min-width: 86px;
}

/* 电脑端同样不整页滚：滚动条长在日志列表上，页头、筛选、页码都钉住；
   滚动条按 Element 的调子：细、浅灰、悬停加深 */
@media (min-width: 769px) {
  .page-fill {
    display: flex;
    flex-direction: column;
    flex: 1;
    min-height: 0;
  }

  .log-panel {
    flex: 1;
    min-height: 0;
    overflow-y: auto;
    overscroll-behavior: contain;
    /* 不要写 scrollbar-width / scrollbar-color：Chromium 认了标准属性就会丢掉
       下面的 ::-webkit-scrollbar 自定义，回退成带上下箭头的系统滚动条 */
  }

  .log-panel::-webkit-scrollbar {
    width: 10px;
    height: 10px;
  }

  /* 四个控件并成一行：搜索框和日期按比例分掉剩余宽度，别让「查询」孤零零掉到第二行 */
  .f-key {
    flex: 1 1 160px;
    min-width: 140px;
  }

  .f-date {
    flex: 1 1 230px;
    width: auto;
    min-width: 210px;
  }

  .filters > .el-button {
    flex: none;
  }

  .log-panel::-webkit-scrollbar-track {
    background: transparent;
  }

  .log-panel::-webkit-scrollbar-thumb {
    background: rgba(144, 147, 153, 0.32);
    border: 3px solid transparent;
    border-radius: 8px;
    background-clip: content-box;
  }

  .log-panel:hover::-webkit-scrollbar-thumb {
    background: rgba(144, 147, 153, 0.5);
    border: 3px solid transparent;
    background-clip: content-box;
  }
}

@media (max-width: 768px) {
  /* 手机按钮小一号，定宽也跟着收 */
  .refresh-btn {
    min-width: 70px;
  }

  /* 手机不整页滚：标题与筛选固定，只有日志列表滚动 */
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

  .log-panel {
    flex: 1;
    min-height: 0;
    overflow-y: auto;
    overscroll-behavior: contain;
    -webkit-overflow-scrolling: touch;
    scrollbar-width: none;
    padding-bottom: 10px;
  }

  .log-panel::-webkit-scrollbar {
    width: 0;
    height: 0;
  }

  .filters {
    gap: 8px;
  }

  /* 手机上把顶部压缩：说明文字收掉，操作类型和搜索框并成一行，把纵向空间留给日志列表 */
  .page-sub {
    display: none;
  }

  .f-action {
    flex: 0 0 112px;
    width: auto;
  }

  .f-key {
    flex: 1 1 0;
    width: auto;
    min-width: 0;
  }

  /* 日期区间单独占第二行，「查询」按钮留在第一行右端：三行压成两行，列表多露一截 */
  .f-date {
    flex: 1 1 100%;
    order: 3;
  }

  .filters {
    padding: 10px 12px;
    margin-bottom: 10px;
  }

  .filters > .el-button {
    flex: none;
    order: 2;
    margin-left: 0;
  }

  .log-row {
    flex-direction: column;
    gap: 6px;
  }

  /* 时间和日期并成一行横排，窄屏也不会被挤成竖条 */
  .log-time {
    width: auto;
    flex-direction: row;
    align-items: baseline;
    gap: 8px;
  }

  .log-time .t {
    order: 2;
    font-size: 12.5px;
  }

  .log-time .d {
    order: 1;
    font-size: 12px;
  }

  .log-ip {
    display: none;
  }

  .pager-row {
    flex: none;
    padding: 8px 12px calc(82px + env(safe-area-inset-bottom));
    border-top: 1px solid var(--line-2);
    background: var(--bg);
  }
}
</style>
