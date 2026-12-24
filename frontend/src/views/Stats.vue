<template>
  <div v-loading="loading">
    <div class="page-head">
      <div>
        <h2 class="page-title">统计汇总</h2>
        <p class="page-sub">按当前全部记录汇总，不收筛选条件影响</p>
      </div>
    </div>

    <div class="kpis">
      <div class="kpi">
        <span class="label">记录总数</span>
        <span class="value num">{{ overview.totalCount }}<em>笔</em></span>
      </div>
      <div class="kpi">
        <span class="label">累计收到</span>
        <span class="value in num">¥ {{ fmt(overview.totalIn) }}</span>
      </div>
      <div class="kpi">
        <span class="label">累计送出</span>
        <span class="value out num">¥ {{ fmt(overview.totalOut) }}</span>
      </div>
      <div class="kpi">
        <span class="label">净额（收到 − 送出）</span>
        <span class="value num" :class="net >= 0 ? 'in' : 'out'">
          {{ net >= 0 ? '+' : '−' }} ¥ {{ fmt(Math.abs(net)) }}
        </span>
        <span class="kpi-note">{{ net >= 0 ? '人情盈余' : '人情待还' }}</span>
      </div>
    </div>

    <div class="panel">
      <h3 class="block-title">
        按往来对象汇总
        <span class="hint">条形长度按本表最大值缩放</span>
      </h3>
      <div v-if="contactStats.length" class="bars">
        <div v-for="row in contactStats" :key="row.contactId" class="bar-row">
          <div class="bar-head">
            <span class="name">
              <span class="avatar-sm">{{ (row.contactName || '?').slice(0, 1) }}</span>
              {{ row.contactName || '未指定' }}
            </span>
            <span class="count num">{{ row.count }} 笔</span>
            <span class="amounts num">
              <em v-if="row.totalIn > 0" class="in">收 {{ fmt(row.totalIn) }}</em>
              <em v-if="row.totalOut > 0" class="out">送 {{ fmt(row.totalOut) }}</em>
            </span>
          </div>
          <div class="bar-track">
            <div class="bar in" :style="{ width: pct(row.totalIn, contactMax) }">
              <span v-if="row.totalIn > 0" class="bar-val num">收 {{ fmt(row.totalIn) }}</span>
            </div>
            <div class="bar out" :style="{ width: pct(row.totalOut, contactMax) }">
              <span v-if="row.totalOut > 0" class="bar-val num">送 {{ fmt(row.totalOut) }}</span>
            </div>
          </div>
        </div>
      </div>
      <el-empty v-else :image-size="70" description="还没有可统计的往来记录" />
    </div>

    <div class="panel">
      <h3 class="block-title">按月汇总</h3>
      <div v-if="monthStats.length" class="bars">
        <div v-for="row in monthStats" :key="row.month" class="bar-row">
          <div class="bar-head">
            <span class="name num">{{ row.month }}</span>
            <span class="count num">{{ row.count }} 笔</span>
            <span class="amounts num">
              <em v-if="row.totalIn > 0" class="in">收 {{ fmt(row.totalIn) }}</em>
              <em v-if="row.totalOut > 0" class="out">送 {{ fmt(row.totalOut) }}</em>
            </span>
          </div>
          <div class="bar-track">
            <div class="bar in" :style="{ width: pct(row.totalIn, monthMax) }">
              <span v-if="row.totalIn > 0" class="bar-val num">收 {{ fmt(row.totalIn) }}</span>
            </div>
            <div class="bar out" :style="{ width: pct(row.totalOut, monthMax) }">
              <span v-if="row.totalOut > 0" class="bar-val num">送 {{ fmt(row.totalOut) }}</span>
            </div>
          </div>
        </div>
      </div>
      <el-empty v-else :image-size="70" description="还没有可统计的往来记录" />
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { overview as fetchOverview, byContact, byMonth } from '../api/stats'

const loading = ref(false)
const overview = ref({ totalCount: 0, totalIn: 0, totalOut: 0 })
const contactStats = ref([])
const monthStats = ref([])

const net = computed(() => Number(overview.value.totalIn || 0) - Number(overview.value.totalOut || 0))

const contactMax = computed(() =>
  Math.max(1, ...contactStats.value.map((r) => Math.max(Number(r.totalIn || 0), Number(r.totalOut || 0))))
)
const monthMax = computed(() =>
  Math.max(1, ...monthStats.value.map((r) => Math.max(Number(r.totalIn || 0), Number(r.totalOut || 0))))
)

function fmt(v) {
  return v == null ? '0.00' : Number(v).toFixed(2)
}

function pct(v, max) {
  const n = Number(v || 0)
  if (!n) return '0%'
  // 留出 8% 最小可见宽度，避免小额几乎看不见
  return `${Math.max(8, Math.round((n / max) * 100))}%`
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
.kpis {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 12px;
  margin-bottom: 16px;
}

.kpi {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 16px;
  background: var(--panel);
  border: 1px solid var(--line);
  border-radius: var(--radius);
  box-shadow: var(--shadow-1);
}

.kpi .label {
  font-size: 12.5px;
  color: var(--ink-3);
}

.kpi .value {
  font-size: 24px;
  font-weight: 700;
  letter-spacing: -0.5px;
}

.kpi .value em {
  font-size: 12px;
  font-style: normal;
  font-weight: 500;
  color: var(--ink-3);
  margin-left: 4px;
}

.kpi .value.in {
  color: var(--brand);
}

.kpi .value.out {
  color: var(--accent);
}

.kpi-note {
  font-size: 11.5px;
  color: var(--ink-3);
}

/* 条形 */
.bars {
  display: grid;
  gap: 14px;
}

.bar-row {
  display: grid;
  gap: 6px;
}

.bar-head {
  display: flex;
  align-items: baseline;
  gap: 10px;
}

.bar-head .name {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-size: 13.5px;
  font-weight: 550;
}

.avatar-sm {
  width: 22px;
  height: 22px;
  border-radius: 50%;
  display: grid;
  place-items: center;
  background: #f1efe9;
  color: #7a6f60;
  font-size: 11.5px;
  font-weight: 600;
}

.bar-head .count {
  font-size: 12px;
  color: var(--ink-3);
}

/* 窄屏才把金额挪到标题行，条内文字隐藏 */
.amounts {
  display: none;
  margin-left: auto;
  gap: 8px;
  font-size: 12px;
}

.amounts em {
  font-style: normal;
}

.amounts em.in {
  color: var(--brand);
}

.amounts em.out {
  color: var(--accent);
}

.bar-track {
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.bar {
  height: 16px;
  min-height: 3px;
  border-radius: 5px;
  display: flex;
  align-items: center;
  transition: width 0.35s ease;
}

.bar.in {
  background: linear-gradient(90deg, #4f9a83, #7fb3a1);
}

.bar.out {
  background: linear-gradient(90deg, #cf8b5e, #dcae8c);
}

.bar-val {
  padding: 0 8px;
  font-size: 11px;
  color: #fff;
  white-space: nowrap;
}

@media (max-width: 980px) {
  .kpis {
    grid-template-columns: repeat(2, 1fr);
  }
}

@media (max-width: 560px) {
  .kpis {
    grid-template-columns: repeat(2, 1fr);
    gap: 10px;
  }
  .kpi {
    padding: 12px;
  }
  .kpi .value {
    font-size: 18px;
    letter-spacing: -0.3px;
  }
  .bar-val {
    display: none;
  }
  .amounts {
    display: inline-flex;
  }
}
</style>
