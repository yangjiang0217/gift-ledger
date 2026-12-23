<template>
  <div>
    <div class="toolbar">
      <el-input v-model="query.keyword" placeholder="关键字" clearable style="width: 160px" @keyup.enter="load" />
      <el-select v-model="query.direction" placeholder="方向" clearable style="width: 110px">
        <el-option label="收到" value="收到" />
        <el-option label="送出" value="送出" />
      </el-select>
      <el-select v-model="query.contactId" placeholder="往来对象" clearable style="width: 160px">
        <el-option v-for="c in contacts" :key="c.id" :label="c.name" :value="c.id" />
      </el-select>
      <el-date-picker v-model="dateRange" type="daterange" range-separator="至" start-placeholder="开始" end-placeholder="结束" />
      <el-button type="primary" @click="load">查询</el-button>
      <el-button @click="onExport">导出 Excel</el-button>
      <el-button v-if="writable" type="success" @click="openCreate">新增记录</el-button>
    </div>

    <el-table :data="list" v-loading="loading" border>
      <el-table-column prop="recordDate" label="日期" width="110" />
      <el-table-column prop="contactName" label="往来对象" min-width="100" />
      <el-table-column prop="direction" label="方向" width="80">
        <template #default="{ row }">
          <el-tag :type="row.direction === '收到' ? 'success' : 'warning'" size="small">{{ row.direction }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="reason" label="事由" min-width="90" />
      <el-table-column prop="giftCategory" label="类型" min-width="90" />
      <el-table-column prop="amount" label="金额" width="110" align="right">
        <template #default="{ row }">
          {{ row.amount != null ? Number(row.amount).toFixed(2) : '—' }}
        </template>
      </el-table-column>
      <el-table-column prop="giftContent" label="明细" min-width="140" />
      <el-table-column prop="remark" label="备注" min-width="120" />
      <el-table-column label="操作" width="150" v-if="writable">
        <template #default="{ row }">
          <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
          <el-button link type="danger" @click="onDelete(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      class="pager"
      :current-page="query.pageNum"
      :page-size="query.pageSize"
      :total="total"
      layout="prev, pager, next, total"
      @current-change="onPageChange"
    />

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
        </el-form-item>
        <el-form-item label="明细">
          <el-input v-model="form.giftContent" placeholder="物品名称 / 说明" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" />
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
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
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
const query = reactive({ pageNum: 1, pageSize: 20, keyword: '', direction: '', contactId: null })
const dialogVisible = ref(false)
const saving = ref(false)
const form = reactive({
  id: null, contactId: null, recordDate: '', reason: '', giftCategory: '',
  amount: null, giftContent: '', direction: '收到', remark: '', version: null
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

function onPageChange(page) {
  query.pageNum = page
  load()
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
    load()
  } finally {
    saving.value = false
  }
}

async function onDelete(row) {
  await ElMessageBox.confirm('确定删除该条记录吗？', '提示', { type: 'warning' })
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
.toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-bottom: 16px;
}
.pager {
  margin-top: 16px;
  justify-content: flex-end;
}
</style>
