<template>
  <div v-loading="loading">
    <el-row :gutter="16">
      <el-col :span="8">
        <el-card shadow="never">
          <div class="stat-label">记录总数</div>
          <div class="stat-value">{{ overview.totalCount }}</div>
        </el-card>
      </el-col>
      <el-col :span="8">
        <el-card shadow="never">
          <div class="stat-label">累计收到</div>
          <div class="stat-value in">¥ {{ fmt(overview.totalIn) }}</div>
        </el-card>
      </el-col>
      <el-col :span="8">
        <el-card shadow="never">
          <div class="stat-label">累计送出</div>
          <div class="stat-value out">¥ {{ fmt(overview.totalOut) }}</div>
        </el-card>
      </el-col>
    </el-row>

    <h3>按往来对象汇总</h3>
    <el-table :data="contactStats" border>
      <el-table-column prop="contactName" label="对象" min-width="120" />
      <el-table-column prop="count" label="笔数" width="90" />
      <el-table-column label="收到" align="right">
        <template #default="{ row }">¥ {{ fmt(row.totalIn) }}</template>
      </el-table-column>
      <el-table-column label="送出" align="right">
        <template #default="{ row }">¥ {{ fmt(row.totalOut) }}</template>
      </el-table-column>
    </el-table>

    <h3 class="mt">按月汇总</h3>
    <el-table :data="monthStats" border>
      <el-table-column prop="month" label="月份" width="120" />
      <el-table-column prop="count" label="笔数" width="90" />
      <el-table-column label="收到" align="right">
        <template #default="{ row }">¥ {{ fmt(row.totalIn) }}</template>
      </el-table-column>
      <el-table-column label="送出" align="right">
        <template #default="{ row }">¥ {{ fmt(row.totalOut) }}</template>
      </el-table-column>
    </el-table>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { overview as fetchOverview, byContact, byMonth } from '../api/stats'

const loading = ref(false)
const overview = ref({ totalCount: 0, totalIn: 0, totalOut: 0 })
const contactStats = ref([])
const monthStats = ref([])

function fmt(v) {
  return v == null ? '0.00' : Number(v).toFixed(2)
}

async function load() {
  loading.value = true
  try {
    overview.value = await fetchOverview()
    contactStats.value = await byContact()
    monthStats.value = await byMonth()
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.stat-label {
  color: #888;
  font-size: 14px;
}
.stat-value {
  font-size: 24px;
  font-weight: 600;
  margin-top: 8px;
}
.stat-value.in {
  color: #16a34a;
}
.stat-value.out {
  color: #ea580c;
}
.mt {
  margin-top: 24px;
}
h3 {
  margin: 20px 0 12px;
}
</style>
