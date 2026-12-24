<template>
  <div class="page page-fill">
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
        <el-input
          v-model="keyword"
          class="kw"
          placeholder="搜索姓名或地址"
          clearable
          :prefix-icon="Search"
        />
        <span class="tip">姓名可能重名，同名对象靠地址区分</span>
      </div>
    </div>

    <div v-loading="loading" class="grid" :class="{ 'no-pager': total <= pageSize }">
      <article v-for="row in list" :key="row.id" class="person-card">
        <header class="head">
          <span class="avatar">{{ (row.name || '?').slice(0, 1) }}</span>
          <div class="ident">
            <h3>{{ row.name }}</h3>
            <span class="addr" :class="{ none: !row.address }">
              {{ row.address || '未填地址' }}
            </span>
          </div>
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

        <p v-if="row.remark" class="remark">{{ row.remark }}</p>

        <footer v-if="writable" class="actions">
          <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
          <el-button link type="danger" @click="onDelete(row)">删除</el-button>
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
      <el-pagination
        v-model:current-page="pageNum"
        :page-size="pageSize"
        :total="total"
        layout="prev, pager, next"
        background
        small
        hide-on-single-page
      />
    </div>

    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑对象' : '新增对象'" width="420px">
      <el-form :model="form" label-width="60px">
        <el-form-item label="姓名">
          <el-input v-model="form.name" placeholder="如：张三" />
        </el-form-item>
        <el-form-item label="地址">
          <el-input v-model="form.address" placeholder="如：幸福小区 3-2-501" />
          <div class="form-tip">出现同名对象时必填，用来区分是哪一位</div>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" placeholder="选填，如：大舅、老同事" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="onSave">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Search } from '@element-plus/icons-vue'
import { pageContacts, createContact, updateContact, deleteContact } from '../api/contact'
import { byContact } from '../api/stats'

const user = JSON.parse(localStorage.getItem('user') || '{}')
const writable = computed(() => user.role !== 'viewer')

const list = ref([])
const statsMap = ref({})
const loading = ref(false)
const keyword = ref('')
const total = ref(0)
const pageNum = ref(1)
const pageSize = 24
const dialogVisible = ref(false)
const saving = ref(false)
const form = reactive({ id: null, name: '', address: '', remark: '' })

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize)))

function fmt(v) {
  return Number(v || 0).toFixed(2)
}

async function load() {
  loading.value = true
  try {
    const data = await pageContacts({
      pageNum: pageNum.value,
      pageSize,
      keyword: keyword.value || undefined
    })
    list.value = data.records || []
    total.value = data.total || 0
    loadStats()
  } finally {
    loading.value = false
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

watch(pageNum, () => load())

function openCreate() {
  Object.assign(form, { id: null, name: '', address: '', remark: '' })
  dialogVisible.value = true
}

function openEdit(row) {
  Object.assign(form, {
    id: row.id,
    name: row.name,
    address: row.address || '',
    remark: row.remark || ''
  })
  dialogVisible.value = true
}

async function onSave() {
  if (!form.name || !form.name.trim()) {
    ElMessage.warning('姓名不能为空')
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

async function onDelete(row) {
  await ElMessageBox.confirm(
    `确定删除对象「${row.name}」吗？若已有往来记录，需先处理这些记录。`,
    '删除对象',
    { type: 'warning', confirmButtonText: '确定删除', cancelButtonText: '取消' }
  )
  try {
    await deleteContact(row.id)
    ElMessage.success('已删除')
    if (list.value.length === 1 && pageNum.value > 1) {
      pageNum.value -= 1
    } else {
      load()
    }
  } catch (e) {
    // 后端已给出原因（如存在关联记录）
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

.grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(268px, 1fr));
  gap: 14px;
  min-height: 80px;
}

.empty-wrap {
  grid-column: 1 / -1;
  background: var(--panel);
  border: 1px solid var(--line);
  border-radius: var(--radius);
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
  transition: box-shadow 0.18s, transform 0.18s, border-color 0.18s;
}

.person-card:hover {
  border-color: #ddd7f6;
  box-shadow: var(--shadow-2);
  transform: translateY(-1px);
}

.head {
  display: flex;
  align-items: center;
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

.remark {
  margin: 0;
  font-size: 12.5px;
  color: var(--ink-3);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  padding-top: 4px;
  border-top: 1px dashed var(--line-2);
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
  .search-bar .kw {
    width: 100%;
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
    padding: 8px 2px calc(84px + env(safe-area-inset-bottom));
  }
  .pager-row .total-hint {
    display: none;
  }
  .pager-row :deep(.el-pagination) {
    margin-left: auto;
  }
}
</style>
