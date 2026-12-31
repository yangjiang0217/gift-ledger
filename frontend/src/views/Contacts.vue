<template>
  <div class="page page-fill fill-list">
    <div class="app-sticky">
      <div class="page-head">
        <div>
          <h2 class="page-title">往来对象</h2>
          <p class="page-sub">
            共 <span class="num">{{ total }}</span> 位
            <template v-if="keyword">· 关键字「{{ keyword }}」</template>
          </p>
        </div>
        <el-button v-if="writable" type="primary" @click="openCreate">新增对象</el-button>
      </div>

      <div class="panel search-bar">
        <el-input autocomplete="off"
          v-model="keyword"
          class="kw"
          placeholder="搜索姓名或地址"
          maxlength="50"
          clearable
          :prefix-icon="Search"
        />
        <span class="tip">姓名可能重名，同名对象靠地址区分</span>
        <label class="show-off">
          <el-switch v-model="showDisabled" size="small" @change="reload" />
          <span>显示已停用</span>
        </label>
      </div>
    </div>

    <div ref="gridRef" class="grid" :class="{ 'no-pager': total <= pageSize, loading }">
      <article
        v-for="row in list"
        :key="row.id"
        class="person-card"
        :class="{ off: row.status === 0 }"
      >
        <header class="head">
          <span class="avatar">{{ (row.name || '?').slice(0, 1) }}</span>
          <div class="ident">
            <h3>
              {{ row.name }}
              <em v-if="row.status === 0" class="off-tag">已停用</em>
            </h3>
            <span class="addr" :class="{ none: !row.address }">
              {{ row.address || '未填地址' }}
            </span>
          </div>
          <!-- 备注贴着卡片右边、跟姓名同一行，不再单独占一行正文 -->
          <span v-if="row.remark" class="remark" :title="row.remark">{{ row.remark }}</span>
        </header>

        <div v-if="statsMap[row.id]" class="stat-row">
          <span class="stat">
            <b class="num">{{ statsMap[row.id].count }}</b> 笔往来
          </span>
          <span v-if="statsMap[row.id].totalIn > 0" class="stat in">
            收 <b class="num">¥{{ fmt(statsMap[row.id].totalIn) }}</b>
          </span>
          <span v-if="statsMap[row.id].totalOut > 0" class="stat out">
            送 <b class="num">¥{{ fmt(statsMap[row.id].totalOut) }}</b>
          </span>
        </div>

        <footer class="actions">
          <el-button link type="primary" class="open-records" @click.stop="goRecords(row)">
            往来记录
            <span class="chev" aria-hidden="true">›</span>
          </el-button>
          <template v-if="writable">
            <el-button link type="primary" @click.stop="openEdit(row)">编辑</el-button>
            <el-button v-if="row.status === 0" link type="success" @click.stop="onToggleStatus(row, 1)">
              恢复启用
            </el-button>
            <el-button v-else link type="warning" @click.stop="onToggleStatus(row, 0)">停用</el-button>
          </template>
        </footer>
      </article>

      <div v-if="!loading && !list.length" class="empty-wrap">
        <el-empty
          :image-size="76"
          :description="keyword ? '没有匹配的对象，换个关键字 👀' : '还没有往来对象，先加一位家人吧 🙌'"
        >
          <el-button v-if="writable" type="primary" @click="openCreate">新增对象</el-button>
          <el-button v-else-if="keyword" text @click="keyword = ''">清空关键字</el-button>
        </el-empty>
      </div>
    </div>

    <div v-if="total > pageSize" class="pager-row">
      <span class="total-hint num">第 {{ pageNum }} / {{ totalPages }} 页</span>
      <ListPager
        v-model:page-num="pageNum"
        :page-size="pageSize"
        :total="total"
        layout="prev, pager, next"
      />
    </div>

    <el-dialog v-if="dialogVisible" v-model="dialogVisible" :title="form.id ? '编辑对象' : '新增对象'" width="420px">
      <el-form :model="form" label-width="60px">
        <el-form-item label="姓名">
          <el-input autocomplete="off" v-model="form.name" maxlength="50" placeholder="如：张三" />
        </el-form-item>
        <el-form-item label="地址">
          <el-input autocomplete="off" v-model="form.address" maxlength="200" placeholder="如：幸福小区 3-2-501" />
          <div class="form-tip">出现同名对象时必填，用来区分是哪一位</div>
        </el-form-item>
        <el-form-item label="备注">
          <el-input autocomplete="off" v-model="form.remark" type="textarea" :rows="2" maxlength="500" show-word-limit placeholder="选填，如：大舅、老同事" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" :disabled="!dirty" @click="onSave">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Search } from '@element-plus/icons-vue'
import { pageContacts, createContact, updateContact, changeContactStatus } from '../api/contact'
import { byContact } from '../api/stats'
/* 分页：桌面上是完整页码，手机上收成上一页/下一页，见组件内说明 */
import ListPager from '../components/ListPager.vue'

const user = JSON.parse(localStorage.getItem('user') || '{}')
const writable = computed(() => user.role !== 'viewer')

const list = ref([])
/* 手机上是整块列表自己滚，翻页要能把它拨回顶部 */
const gridRef = ref(null)
const statsMap = ref({})
const loading = ref(false)
const keyword = ref('')
const total = ref(0)
const pageNum = ref(1)
const pageSize = 24
// 对象不删除，只有停用；默认只看启用的，需要时手动放开
const showDisabled = ref(false)
const dialogVisible = ref(false)
const saving = ref(false)
const form = reactive({ id: null, name: '', address: '', remark: '' })

/* 打开编辑时留一份快照：姓名、地址、备注一个字都没改就说明「保存」没有意义，
   按钮置灰、onSave 也直接返回，免得日志里多一条什么都没变的记录 */
const origin = ref(null)
function snap(f) {
  return {
    name: (f.name || '').trim(),
    address: (f.address || '').trim(),
    remark: (f.remark || '').trim()
  }
}
const dirty = computed(() => {
  if (!form.id || !origin.value) return true
  const now = snap(form)
  return now.name !== origin.value.name
    || now.address !== origin.value.address
    || now.remark !== origin.value.remark
})

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize)))
/* 列表请求序号：只认最后一次发出去的结果，早先的回包一律丢弃 */
let loadSeq = 0

function fmt(v) {
  return Number(v || 0).toFixed(2)
}

async function load() {
  /* 快速连打关键字时会发出多个请求，晚发的先回、先发的后回就会把列表刷成上一次的结果；
     这里给每次请求编号，回来时对不上号就丢弃 */
  const seq = ++loadSeq
  loading.value = true
  try {
    const data = await pageContacts({
      pageNum: pageNum.value,
      pageSize,
      keyword: keyword.value || undefined,
      includeDisabled: showDisabled.value ? 'true' : 'false'
    })
    if (seq !== loadSeq) return
    list.value = data.records || []
    total.value = data.total || 0
    loadStats()
  } finally {
    if (seq === loadSeq) loading.value = false
  }
}

/* 往来笔数只查当前页这些对象，对象上千时也不会把统计接口拖重 */
async function loadStats() {
  const ids = list.value.map((r) => r.id)
  if (!ids.length) {
    statsMap.value = {}
    return
  }
  try {
    const rows = await byContact({ ids: ids.join(',') })
    const map = {}
    ;(rows || []).forEach((r) => {
      map[r.contactId] = r
    })
    statsMap.value = map
  } catch (e) {
    statsMap.value = {}
  }
}

let timer = null
watch(keyword, () => {
  if (timer) clearTimeout(timer)
  timer = setTimeout(() => {
    pageNum.value = 1
    load()
  }, 260)
})

/* 翻页后回到列表顶部，否则第二页一打开就停在中间 */
watch(pageNum, () => {
  if (gridRef.value) gridRef.value.scrollTop = 0
  load()
})

/* 切换“显示已停用”时回到第一页重查：页码变了就交给上面的 watch，别再叠一次请求 */
function reload() {
  if (pageNum.value === 1) load()
  else pageNum.value = 1
}

const router = useRouter()

/* 只从卡片底部的「往来记录」按钮进：看这位的全部人情往来，记录页按 contactId 筛好 */
function goRecords(row) {
  // 站内跳转一律 replace，不往浏览器历史里压条目
  router.replace({ path: '/records', query: { contactId: row.id } })
}

function openCreate() {
  Object.assign(form, { id: null, name: '', address: '', remark: '' })
  origin.value = null
  dialogVisible.value = true
}

function openEdit(row) {
  Object.assign(form, {
    id: row.id,
    name: row.name,
    address: row.address || '',
    remark: row.remark || ''
  })
  origin.value = snap(row)
  dialogVisible.value = true
}

async function onSave() {
  if (!form.name || !form.name.trim()) {
    ElMessage.warning('姓名不能为空')
    return
  }
  // 编辑时什么都没改：不发请求，直接收起弹窗
  if (form.id && !dirty.value) {
    ElMessage.info('没有改动')
    dialogVisible.value = false
    return
  }
  saving.value = true
  try {
    if (form.id) {
      await updateContact(form)
    } else {
      await createContact(form)
    }
    ElMessage.success('保存成功')
    dialogVisible.value = false
    load()
  } catch (e) {
    // 同名同地址、同名未填地址等冲突由后端给出原因，拦截器已提示
  } finally {
    saving.value = false
  }
}

/* 对象不物理删除：日志里引用了对象姓名与地址，删掉就悬空；停用后历史记录照常显示 */
async function onToggleStatus(row, status) {
  const off = status === 0
  await ElMessageBox.confirm(
    off
      ? `确定停用「${row.name}」吗？停用后记账时选不到它，已有的往来记录仍会正常显示，随时可以恢复启用。`
      : `确定恢复启用「${row.name}」吗？恢复后记账时可以重新选到它。`,
    off ? '停用对象' : '恢复启用',
    {
      type: 'warning',
      confirmButtonText: off ? '确定停用' : '确定启用',
      confirmButtonClass: off ? 'el-button--danger' : '',
      cancelButtonText: '取消'
    }
  )
  try {
    await changeContactStatus(row.id, status)
    ElMessage.success(off ? '已停用' : '已启用')
    // 停用后本页可能少一条，补一次加载；只看启用时把最后一条停掉就回到上一页
    if (off && !showDisabled.value && list.value.length === 1 && pageNum.value > 1) {
      pageNum.value -= 1
      load()
    } else {
      load()
    }
  } catch (e) {
    // 拦截器已提示原因
  }
}

onMounted(() => {
  load()
  window.addEventListener('gift:records-changed', load)
})

onUnmounted(() => {
  window.removeEventListener('gift:records-changed', load)
})
</script>

<style scoped>
.search-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  padding: 12px 16px;
  margin-bottom: 14px;
}

.search-bar .kw {
  width: 280px;
}

.search-bar .tip {
  font-size: 12.5px;
  color: var(--ink-3);
}

.search-bar .show-off {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  margin-left: auto;
  font-size: 12.5px;
  color: var(--ink-3);
  cursor: pointer;
  user-select: none;
}

.grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(268px, 1fr));
  gap: 14px;
  min-height: 80px;
  /* 卡片数量少（例如只有两张）时，网格容器仍是整屏高：
     默认的 align-content 会把这点剩余高度全分给那一行，卡片被拉成通顶。
     钉住顶部后，行高只由卡片内容和 min-height 决定 */
  align-content: start;
}

.empty-wrap {
  grid-column: 1 / -1;
  background: var(--panel);
  border: 1px solid var(--line);
  border-radius: var(--radius);
}

/* 一条都没有时网格里只有这块空状态：保持原来的铺满整屏观感，
   不受上面 align-content: start 的影响（有卡片时才会走到 start） */
.grid:has(.empty-wrap) {
  align-content: stretch;
}

.open-records .chev {
  display: inline-block;
  margin-left: 2px;
  font-size: 14px;
  transform: translateY(-1px);
}

.person-card {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 16px;
  background: var(--panel);
  border: 1px solid var(--line);
  border-radius: var(--radius);
  box-shadow: var(--shadow-1);
  transition: opacity 0.12s ease, box-shadow 0.18s, transform 0.18s, border-color 0.18s;
}

/* 电脑端卡片给个最小高度：同一行的卡片自动等高、翻页不会上下跳。
   高度按「头像行 + 统计条 + 操作条 + 内外边距」的实际内容定，别留太大空白 */
@media (min-width: 769px) {
  .person-card {
    min-height: 152px;
  }

  /* 电脑端整页不滚：标题、搜索、页码钉着，只有卡片网格自己滚，
     滚动条就长在网格右侧，照着 Element 的调子做细的 */
  .page-fill {
    display: flex;
    flex-direction: column;
    flex: 1;
    min-height: 0;
  }

  .grid {
    flex: 1;
    min-height: 0;
    overflow-y: auto;
    overscroll-behavior: contain;
    /* 给滚动条让出一点距离，卡片不至于贴着条 */
    padding-right: 6px;
    padding-bottom: 4px;
    /* 不要写 scrollbar-width / scrollbar-color：Chromium 认了标准属性就会丢掉
       下面的 ::-webkit-scrollbar 自定义，回退成带上下箭头的系统滚动条 */
  }

  .grid::-webkit-scrollbar {
    width: 10px;
    height: 10px;
  }

  .grid::-webkit-scrollbar-track {
    background: transparent;
  }

  .grid::-webkit-scrollbar-thumb {
    background: rgba(144, 147, 153, 0.32);
    border: 3px solid transparent;
    border-radius: 8px;
    background-clip: content-box;
  }

  .grid:hover::-webkit-scrollbar-thumb {
    background: rgba(144, 147, 153, 0.5);
    border: 3px solid transparent;
    background-clip: content-box;
  }
}

/* 翻页时卡片淡淡变浅，不铺白底遮罩，免得整块闪一下 */
.grid.loading .person-card {
  opacity: 0.45;
}

/* 停用的对象弱化显示，一眼能区分但不消失 */
.person-card.off {
  opacity: 0.72;
  background: #fbfaff;
}

.off-tag {
  margin-left: 6px;
  font-style: normal;
  font-size: 11px;
  font-weight: 500;
  padding: 1px 6px;
  border-radius: 6px;
  color: var(--ink-3);
  background: rgba(155, 150, 184, 0.16);
  vertical-align: middle;
}

/* 卡片整块不再响应点击，避免和编辑、停用、往来记录按钮抢；hover 也不再上浮，
   免得看着像能点。要看看这位的往来，只走卡片底部那颗「往来记录」按钮 */

.head {
  display: flex;
  align-items: flex-start;
  gap: 12px;
}

.avatar {
  width: 42px;
  height: 42px;
  flex: none;
  border-radius: 14px;
  display: grid;
  place-items: center;
  background: linear-gradient(160deg, #efeaff, #e2fbff);
  color: var(--brand);
  font-weight: 700;
  font-size: 17px;
}

.ident {
  min-width: 0;
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.ident h3 {
  margin: 0;
  font-size: 15.5px;
  font-weight: 650;
}

/* 地址是区分同名对象的关键信息，做成小标签比正文更醒目 */
.addr {
  align-self: flex-start;
  max-width: 100%;
  padding: 1px 8px;
  border-radius: 7px;
  background: var(--brand-soft);
  color: var(--brand);
  font-size: 12px;
  line-height: 1.7;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.addr.none {
  background: var(--line-2);
  color: var(--ink-3);
}

.stat-row {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  padding: 9px 10px;
  border-radius: var(--radius-sm);
  background: #faf9ff;
  font-size: 12.5px;
  color: var(--ink-2);
}

.stat b {
  font-weight: 650;
}

.stat.in {
  color: var(--brand);
}

.stat.out {
  color: var(--accent);
}

/* 备注：贴在卡片右上角，跟姓名同一行，长了就省略、悬停看全 */
.remark {
  margin: 0 0 0 auto;
  flex: none;
  max-width: 44%;
  font-size: 12.5px;
  line-height: 1.4;
  color: var(--ink-3);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.actions {
  display: flex;
  align-items: center;
  gap: 8px;
  padding-top: 4px;
  border-top: 1px dashed var(--line-2);
  /* 卡片定高后内容少的卡留白都堆在中间很怪，把操作条压到底部 */
  margin-top: auto;
}

/* 「往来记录」贴左，编辑/停用那组靠右 */
.actions .open-records {
  margin-right: auto;
}

.form-tip {
  margin-top: 4px;
  font-size: 12px;
  color: var(--ink-3);
  line-height: 1.5;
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

@media (max-width: 768px) {
  /* 页面不整体滚动：标题与搜索栏固定，只有卡片列表滚动 */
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
  /* 手机上搜索框和「显示已停用」挤一行，别让开关单独占一行吃掉列表高度 */
  .search-bar {
    padding: 10px 12px;
    gap: 8px;
    flex-wrap: nowrap;
  }
  .search-bar .kw {
    width: auto;
    flex: 1;
    min-width: 0;
  }
  .search-bar .show-off {
    flex: none;
    margin-left: 0;
    gap: 5px;
  }
  .search-bar .tip {
    display: none;
  }
  .grid {
    grid-template-columns: 1fr;
    flex: 1;
    min-height: 0;
    overflow-y: auto;
    overscroll-behavior: contain;
    -webkit-overflow-scrolling: touch;
    scrollbar-width: none;
    padding: 2px 2px 6px;
  }
  .grid::-webkit-scrollbar {
    width: 0;
    height: 0;
  }
  /* 没有分页条时，最后一张卡片的下方要自己让开底部 Tab，否则编辑/删除被挡住 */
  .grid.no-pager {
    padding-bottom: calc(88px + env(safe-area-inset-bottom));
  }
  .person-card {
    padding: 14px;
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
</style>
