<template>
  <div class="page page-fill">
    <div class="app-sticky">
    <div class="page-head">
      <div>
        <h2 class="page-title">往来对象</h2>
        <p class="page-sub">
          共 <span class="num">{{ list.length }}</span> 位
          <template v-if="keyword">· 关键字「{{ keyword }}」</template>
        </p>
      </div>
      <el-button v-if="writable" type="primary" @click="openCreate">新增联系人</el-button>
    </div>

    <div class="panel search-bar">
      <el-input
        v-model="keyword"
        class="kw"
        placeholder="搜索姓名或电话"
        clearable
        :prefix-icon="Search"
      />
      <span class="tip">点电话可直接拨号；卡片上显示与之往来的笔数</span>
    </div>
    </div>

    <div v-loading="loading" class="grid">
      <article v-for="row in list" :key="row.id" class="person-card">
        <header class="head">
          <span class="avatar">{{ (row.name || '?').slice(0, 1) }}</span>
          <div class="ident">
            <h3>{{ row.name }}</h3>
            <a v-if="row.phone" class="phone num" :href="`tel:${row.phone}`">{{ row.phone }}</a>
            <span v-else class="muted">未留电话</span>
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

        <p v-if="row.address || row.remark" class="extra">
          <span v-if="row.address">{{ row.address }}</span>
          <span v-if="row.remark" class="remark">{{ row.remark }}</span>
        </p>

        <footer v-if="writable" class="actions">
          <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
          <el-button link type="danger" @click="onDelete(row)">删除</el-button>
        </footer>
      </article>

      <div v-if="!loading && !list.length" class="empty-wrap">
        <el-empty :image-size="76" :description="keyword ? '没有匹配的对象' : '还没有往来对象'">
          <el-button v-if="writable" type="primary" @click="openCreate">新增联系人</el-button>
          <el-button v-else-if="keyword" text @click="keyword = ''">清空关键字</el-button>
        </el-empty>
      </div>
    </div>

    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑联系人' : '新增联系人'" width="420px">
      <el-form :model="form" label-width="70px">
        <el-form-item label="姓名">
          <el-input v-model="form.name" placeholder="如：张三" />
        </el-form-item>
        <el-form-item label="电话">
          <el-input v-model="form.phone" placeholder="选填，手机端可直接拨号" />
        </el-form-item>
        <el-form-item label="地址">
          <el-input v-model="form.address" placeholder="选填" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" placeholder="选填，如：老家邻居" />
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
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Search } from '@element-plus/icons-vue'
import { listContacts, createContact, updateContact, deleteContact } from '../api/contact'
import { byContact } from '../api/stats'

const user = JSON.parse(localStorage.getItem('user') || '{}')
const writable = computed(() => user.role !== 'viewer')

const list = ref([])
const statsMap = ref({})
const loading = ref(false)
const keyword = ref('')
const dialogVisible = ref(false)
const saving = ref(false)
const form = reactive({ id: null, name: '', phone: '', address: '', remark: '' })

function fmt(v) {
  return Number(v || 0).toFixed(2)
}

async function load() {
  loading.value = true
  try {
    list.value = await listContacts(keyword.value)
  } finally {
    loading.value = false
  }
}

/* 往来笔数来自既有统计接口，取不到时卡片不显示统计行，不影响主体 */
async function loadStats() {
  try {
    const rows = await byContact()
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
  timer = setTimeout(load, 260)
})

function openCreate() {
  Object.assign(form, { id: null, name: '', phone: '', address: '', remark: '' })
  dialogVisible.value = true
}

function openEdit(row) {
  Object.assign(form, row)
  dialogVisible.value = true
}

async function onSave() {
  if (!form.name) {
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
    loadStats()
  } finally {
    saving.value = false
  }
}

async function onDelete(row) {
  await ElMessageBox.confirm(
    `确定删除联系人「${row.name}」吗？若已有往来记录，需先处理这些记录。`,
    '删除联系人',
    { type: 'warning', confirmButtonText: '确定删除', cancelButtonText: '取消' }
  )
  try {
    await deleteContact(row.id)
    ElMessage.success('已删除')
    load()
    loadStats()
  } catch (e) {
    // 后端已给出原因（如存在关联记录），拦截器已提示
  }
}

onMounted(() => {
  load()
  loadStats()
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
  width: 260px;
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
  border-color: #dcd6ca;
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
  border-radius: 13px;
  display: grid;
  place-items: center;
  background: linear-gradient(160deg, #eef5f2, #e3ece7);
  color: var(--brand);
  font-weight: 700;
  font-size: 17px;
}

.ident {
  min-width: 0;
}

.ident h3 {
  margin: 0 0 2px;
  font-size: 15.5px;
  font-weight: 650;
}

.phone {
  font-size: 13px;
  color: var(--ink-2);
  text-decoration: none;
  border-bottom: 1px dashed #d8d2c6;
}

.phone:hover {
  color: var(--brand);
  border-color: #bcd9cf;
}

.muted {
  font-size: 13px;
  color: var(--ink-3);
}

.stat-row {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  padding: 9px 10px;
  border-radius: var(--radius-sm);
  background: #faf8f4;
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

.extra {
  margin: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
  font-size: 12.5px;
  color: var(--ink-3);
  line-height: 1.7;
}

.extra .remark {
  color: #a39a8d;
}

.actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  padding-top: 4px;
  border-top: 1px dashed var(--line-2);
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
    padding: 2px 2px calc(88px + env(safe-area-inset-bottom));
  }
  .grid::-webkit-scrollbar {
    width: 0;
    height: 0;
  }
}
</style>
