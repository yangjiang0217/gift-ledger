<template>
  <div v-loading="loading" class="stats">
    <div class="page-head">
      <div>
        <h2 class="page-title">人情概览</h2>
        <p class="page-sub">打开就能看家底：收了多少、送了多少、都花在哪类事上</p>
      </div>
    </div>

    <div class="stats-top">
      <div class="kpis">
        <div class="kpi">
          <span class="label">记录总数</span>
          <span class="value num">{{ Math.round(cCount) }}<em>笔</em></span>
          <span class="kpi-note">{{ unknownNote }}</span>
        </div>
        <div class="kpi">
          <span class="label">累计收到</span>
          <span class="value money-in num">¥ {{ fmt(cIn) }}</span>
          <span class="kpi-note">别人随给我的</span>
        </div>
        <div class="kpi">
          <span class="label">累计送出</span>
          <span class="value money-out num">¥ {{ fmt(cOut) }}</span>
          <span class="kpi-note">我随出去的</span>
        </div>
        <div class="kpi">
          <span class="label">净额（收到 − 送出）</span>
          <span class="value num" :class="net >= 0 ? 'money-in' : 'money-out'">
            {{ net >= 0 ? '+' : '−' }}¥{{ fmt(Math.abs(net)) }}
          </span>
          <span class="kpi-note">{{ net >= 0 ? '人情盈余，先收后还' : '人情待还，记得回礼' }}</span>
        </div>
      </div>

      <div class="donut-card">
        <h3 class="block-title">收送占比</h3>
        <div class="donut-wrap">
          <svg viewBox="0 0 120 120" class="donut" aria-hidden="true">
            <defs>
              <linearGradient id="ring-in" x1="0" y1="0" x2="1" y2="1">
                <stop offset="0%" stop-color="#7b5cff" />
                <stop offset="100%" stop-color="#2ee6c8" />
              </linearGradient>
              <linearGradient id="ring-out" x1="0" y1="0" x2="1" y2="1">
                <stop offset="0%" stop-color="#ff6b9d" />
                <stop offset="100%" stop-color="#ffa45c" />
              </linearGradient>
            </defs>
            <circle class="ring-bg" cx="60" cy="60" r="46" />
            <circle class="ring ring-in" cx="60" cy="60" r="46" :style="ringStyle(inPct, 0)" />
            <circle class="ring ring-out" cx="60" cy="60" r="46" :style="ringStyle(outPct, inPct)" />
          </svg>
          <div class="donut-center">
            <span class="dc-label">净额</span>
            <span class="dc-value num" :class="net >= 0 ? 'in' : 'out'">
              {{ net >= 0 ? '+' : '−' }}{{ fmtShort(Math.abs(net)) }}
            </span>
          </div>
        </div>
        <div class="legend">
          <span class="lg"><i class="sw in"></i>收到 {{ inPct }}%</span>
          <span class="lg"><i class="sw out"></i>送出 {{ outPct }}%</span>
        </div>
      </div>
    </div>

    <div class="panel">
      <h3 class="block-title">
        按事由汇总
        <span class="hint">红白喜事这类维度不会随对象变多而膨胀</span>
      </h3>
      <div v-if="reasonStats.length" class="bars stagger">
        <div v-for="row in reasonStats" :key="row.name" class="bar-row">
          <div class="bar-head">
            <span class="name">{{ row.name }}</span>
            <span class="count num">{{ row.count }} 笔</span>
            <span class="amounts num">
              <em v-if="row.totalIn > 0" class="in">收 {{ fmt(row.totalIn) }}</em>
              <em v-if="row.totalOut > 0" class="out">送 {{ fmt(row.totalOut) }}</em>
            </span>
          </div>
          <div class="bar-track">
            <div class="bar in" :style="{ width: pct(row.totalIn, reasonMax) }">
              <span v-if="row.totalIn > 0" class="bar-val num">收 {{ fmt(row.totalIn) }}</span>
            </div>
            <div class="bar out" :style="{ width: pct(row.totalOut, reasonMax) }">
              <span v-if="row.totalOut > 0" class="bar-val num">送 {{ fmt(row.totalOut) }}</span>
            </div>
          </div>
        </div>
      </div>
      <el-empty v-else :image-size="70" description="还没有可统计的往来记录，先记几笔吧 🌱" />
    </div>

    <div class="panel">
      <h3 class="block-title">按月汇总</h3>
      <div v-if="monthStats.length" class="bars stagger">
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
      <el-empty v-else :image-size="70" description="还没有可统计的往来记录，先记几笔吧 🌱" />
    </div>

    <div class="panel">
      <h3 class="block-title">
        按年汇总
        <span class="hint">一年一行，看这几年人情往来的起落</span>
      </h3>
      <div v-if="yearStats.length" class="bars stagger">
        <div v-for="row in yearStats" :key="row.year" class="bar-row">
          <div class="bar-head">
            <span class="name num">{{ row.year }} 年</span>
            <span class="count num">{{ row.count }} 笔</span>
            <span class="amounts num">
              <em v-if="row.totalIn > 0" class="in">收 {{ fmt(row.totalIn) }}</em>
              <em v-if="row.totalOut > 0" class="out">送 {{ fmt(row.totalOut) }}</em>
            </span>
          </div>
          <div class="bar-track">
            <div class="bar in" :style="{ width: pct(row.totalIn, yearMax) }">
              <span v-if="row.totalIn > 0" class="bar-val num">收 {{ fmt(row.totalIn) }}</span>
            </div>
            <div class="bar out" :style="{ width: pct(row.totalOut, yearMax) }">
              <span v-if="row.totalOut > 0" class="bar-val num">送 {{ fmt(row.totalOut) }}</span>
            </div>
          </div>
        </div>
      </div>
      <el-empty v-else :image-size="70" description="还没有跨年的记录 🌱" />
    </div>

    <div class="duo">
      <div class="panel">
        <h3 class="block-title">
          按类型
          <span class="hint">现金、实物、烟酒这类有限分类</span>
        </h3>
        <div v-if="categoryStats.length" class="chips stagger">
          <span v-for="row in categoryStats" :key="row.name" class="chip">
            <b>{{ row.name }}</b>
            <em class="num">{{ row.count }} 笔</em>
            <em class="num flow">收 {{ fmt(row.totalIn) }} / 送 {{ fmt(row.totalOut) }}</em>
          </span>
        </div>
        <el-empty v-else :image-size="60" description="还没有数据 🌱" />
      </div>

      <div class="panel">
        <h3 class="block-title">
          查一位对象的往来
          <span class="hint">对象可能成百上千，按需查不铺开</span>
        </h3>
        <el-select
          v-model="picked"
          class="pick"
          placeholder="输入姓名或地址搜索"
          filterable
          remote
          clearable
          :remote-method="searchContacts"
          :loading="contactLoading"
          @change="onPick"
        >
          <el-option v-for="c in contactOptions" :key="c.id" :label="contactLabel(c)" :value="c.id" />
        </el-select>

        <div v-if="personStat" class="person-sum">
          <div class="ps-head">
            <span class="avatar-sm">{{ (personStat.contactName || '?').slice(0, 1) }}</span>
            <span class="who">
              {{ personStat.contactName }}
              <em v-if="personStat.contactAddress" class="addr">{{ personStat.contactAddress }}</em>
            </span>
          </div>
          <div class="ps-body">
            <span class="ps-item"><b class="num">{{ personStat.count }}</b> 笔往来</span>
            <span class="ps-item in">收 <b class="num">¥{{ fmt(personStat.totalIn) }}</b></span>
            <span class="ps-item out">送 <b class="num">¥{{ fmt(personStat.totalOut) }}</b></span>
          </div>
          <el-button text type="primary" @click="gotoRecords">查看 TA 的全部往来 →</el-button>
        </div>
        <p v-else class="ps-empty">选一位对象，看你们之间收了多少、送了多少。</p>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { overview as fetchOverview, byContact, byMonth, byYear, byReason, byCategory } from '../api/stats'
import { contactOptions as fetchContactOptions } from '../api/contact'

const loading = ref(false)
const overview = ref({ totalCount: 0, totalIn: 0, totalOut: 0, unknownAmountCount: 0 })
const reasonStats = ref([])
const categoryStats = ref([])
const monthStats = ref([])
const yearStats = ref([])

const router = useRouter()
const contactOptions = ref([])
const contactLoading = ref(false)
const picked = ref(null)
const personStat = ref(null)
let contactTimer = null

function contactLabel(c) {
  return c.address ? `${c.name} · ${c.address}` : c.name
}

async function searchContacts(kw) {
  if (contactTimer) clearTimeout(contactTimer)
  contactLoading.value = true
  contactTimer = setTimeout(async () => {
    try {
      contactOptions.value = await fetchContactOptions(kw || '', 20)
    } catch (e) {
      contactOptions.value = []
    } finally {
      contactLoading.value = false
    }
  }, 220)
}

async function onPick(id) {
  if (!id) {
    personStat.value = null
    return
  }
  const rows = await byContact({ ids: id })
  personStat.value = rows && rows.length ? rows[0] : null
}

function gotoRecords() {
  router.push({ path: '/records', query: { contactId: picked.value } })
}

/* 送实物不知道价钱时金额留空，这里说明金额合计没把它们算成 0 元 */
const unknownNote = computed(() => {
  const n = Number(overview.value.unknownAmountCount || 0)
  return n > 0 ? `其中 ${n} 笔未填金额（实物）` : '全部往来条目'
})

const net = computed(() => Number(overview.value.totalIn || 0) - Number(overview.value.totalOut || 0))

const totalFlow = computed(() => Number(overview.value.totalIn || 0) + Number(overview.value.totalOut || 0))
const inPct = computed(() =>
  totalFlow.value > 0 ? Math.round((Number(overview.value.totalIn) / totalFlow.value) * 100) : 0
)
const outPct = computed(() => (totalFlow.value > 0 ? 100 - inPct.value : 0))

/* 环形图：周长 2πr（r=46），按百分比切两段 */
const CIRC = 2 * Math.PI * 46

function ringStyle(percent, offsetPercent) {
  const len = (percent / 100) * CIRC
  const offset = (offsetPercent / 100) * CIRC
  return {
    strokeDasharray: `${len} ${CIRC - len}`,
    strokeDashoffset: `${-offset}`
  }
}

const reasonMax = computed(() =>
  Math.max(1, ...reasonStats.value.map((r) => Math.max(Number(r.totalIn || 0), Number(r.totalOut || 0))))
)
const monthMax = computed(() =>
  Math.max(1, ...monthStats.value.map((r) => Math.max(Number(r.totalIn || 0), Number(r.totalOut || 0))))
)
const yearMax = computed(() =>
  Math.max(1, ...yearStats.value.map((r) => Math.max(Number(r.totalIn || 0), Number(r.totalOut || 0))))
)

function fmt(v) {
  return v == null ? '0.00' : Number(v).toFixed(2)
}

function fmtShort(v) {
  const n = Number(v || 0)
  return n >= 1000 ? `${(n / 1000).toFixed(1)}k` : n.toFixed(0)
}

function pct(v, max) {
  const n = Number(v || 0)
  if (!n) return '0%'
  return `${Math.max(8, Math.round((n / max) * 100))}%`
}

/* 数字滚动：数据到位时从 0 涨到目标值，避免页面“跳”一下 */
function useCountUp(source, duration = 720) {
  const shown = ref(0)
  let raf = null
  watch(
    source,
    (target) => {
      const to = Number(target || 0)
      const from = Number(shown.value || 0)
      const t0 = performance.now()
      cancelAnimationFrame(raf)
      const step = (t) => {
        const p = Math.min(1, (t - t0) / duration)
        const eased = 1 - Math.pow(1 - p, 3)
        shown.value = from + (to - from) * eased
        if (p < 1) raf = requestAnimationFrame(step)
      }
      raf = requestAnimationFrame(step)
    },
    { immediate: true }
  )
  onBeforeUnmount(() => cancelAnimationFrame(raf))
  return shown
}

const cCount = useCountUp(computed(() => overview.value.totalCount))
const cIn = useCountUp(computed(() => overview.value.totalIn))
const cOut = useCountUp(computed(() => overview.value.totalOut))

async function load() {
  loading.value = true
  try {
    overview.value = await fetchOverview()
    reasonStats.value = await byReason({ limit: 12 })
    categoryStats.value = await byCategory({ limit: 12 })
    monthStats.value = await byMonth()
    yearStats.value = await byYear()
    searchContacts('')
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  load()
  // 在别处（含手机中间记账按钮）记完一笔，主页数据跟着更新
  window.addEventListener('gift:records-changed', load)
})

onBeforeUnmount(() => {
  window.removeEventListener('gift:records-changed', load)
})
</script>

<style scoped>
.duo {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: 16px;
  /* 面板间距靠全局 .panel + .panel，.duo 不是 .panel，得自己补上 */
  margin-top: 16px;
}

.chips {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.chip {
  display: inline-flex;
  align-items: baseline;
  gap: 6px;
  padding: 7px 12px;
  border-radius: 12px;
  background: #faf9ff;
  border: 1px solid var(--line);
  font-size: 12.5px;
  color: var(--ink-2);
}

.chip b {
  color: var(--ink);
  font-weight: 650;
}

.chip em {
  font-style: normal;
  color: var(--ink-3);
  font-size: 12px;
}

.pick {
  width: 100%;
  margin-bottom: 10px;
}

.person-sum {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.ps-head {
  display: flex;
  align-items: center;
  gap: 10px;
}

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
  max-width: 220px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.ps-body {
  display: flex;
  flex-wrap: wrap;
  gap: 14px;
  padding: 10px;
  border-radius: var(--radius-sm);
  background: #faf9ff;
  font-size: 12.5px;
  color: var(--ink-2);
}

.ps-item b {
  font-weight: 650;
}

.ps-item.in b {
  color: var(--brand);
}

.ps-item.out b {
  color: var(--accent);
}

.ps-empty {
  margin: 0;
  font-size: 12.5px;
  color: var(--ink-3);
  line-height: 1.7;
}

@media (max-width: 768px) {
  .duo {
    grid-template-columns: 1fr;
  }
}

.stats-top {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 292px;
  gap: 12px;
  margin-bottom: 16px;
  align-items: stretch;
}

.bar-head .who {
  display: inline-flex;
  flex-direction: column;
  min-width: 0;
  line-height: 1.3;
}

.bar-head .who .addr {
  font-style: normal;
  font-size: 11.5px;
  color: var(--ink-3);
  max-width: 200px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.kpis {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.kpi {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 16px;
  background: var(--panel);
  border: 1px solid var(--line);
  border-radius: var(--radius);
  box-shadow: var(--shadow-1);
  overflow: hidden;
  transition: box-shadow 0.24s var(--ease-out), transform 0.24s var(--ease-out);
}

.kpi::after {
  content: '';
  position: absolute;
  right: -30px;
  top: -40px;
  width: 110px;
  height: 110px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(123, 92, 255, 0.16), rgba(123, 92, 255, 0) 70%);
}

.kpi:nth-child(2)::after {
  background: radial-gradient(circle, rgba(46, 230, 200, 0.2), rgba(46, 230, 200, 0) 70%);
}

.kpi:nth-child(3)::after {
  background: radial-gradient(circle, rgba(255, 107, 157, 0.18), rgba(255, 107, 157, 0) 70%);
}

.kpi:nth-child(4)::after {
  background: radial-gradient(circle, rgba(255, 164, 92, 0.18), rgba(255, 164, 92, 0) 70%);
}

@media (hover: hover) and (pointer: fine) {
  .kpi:hover {
    transform: translateY(-2px);
    box-shadow: var(--shadow-2);
  }
}

.kpi .label {
  font-size: 12.5px;
  color: var(--ink-3);
}

.kpi .value {
  font-size: 26px;
  font-weight: 750;
  letter-spacing: -0.8px;
  line-height: 1.2;
}

.kpi .value em {
  font-size: 12px;
  font-style: normal;
  font-weight: 500;
  color: var(--ink-3);
  margin-left: 4px;
  letter-spacing: 0;
}

.kpi-note {
  font-size: 11.5px;
  color: var(--ink-3);
}

/* 环形图 */
.donut-card {
  display: flex;
  flex-direction: column;
  padding: 16px;
  background: var(--panel);
  border: 1px solid var(--line);
  border-radius: var(--radius);
  box-shadow: var(--shadow-1);
}

.donut-card .block-title {
  margin-bottom: 4px;
}

.donut-wrap {
  position: relative;
  flex: 1;
  display: grid;
  place-items: center;
  min-height: 150px;
}

.donut {
  width: 150px;
  height: 150px;
  transform: rotate(-90deg);
}

.ring-bg {
  fill: none;
  stroke: #f1eee8;
  stroke-width: 13;
}

.ring {
  fill: none;
  stroke-width: 13;
  stroke-linecap: round;
  animation: ring-grow 0.9s var(--ease-out) both;
}

.ring-in {
  stroke: url(#ring-in);
}

.ring-out {
  stroke: url(#ring-out);
}

@keyframes ring-grow {
  from {
    stroke-dasharray: 0 999;
  }
}

.donut-center {
  position: absolute;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 2px;
}

.dc-label {
  font-size: 11.5px;
  color: var(--ink-3);
}

.dc-value {
  font-size: 20px;
  font-weight: 750;
  letter-spacing: -0.5px;
}

.dc-value.in {
  color: var(--brand);
}

.dc-value.out {
  color: var(--accent);
}

.legend {
  display: flex;
  justify-content: center;
  gap: 14px;
  padding-top: 10px;
  font-size: 12px;
  color: var(--ink-2);
}

.lg {
  display: inline-flex;
  align-items: center;
  gap: 5px;
}

.sw {
  width: 9px;
  height: 9px;
  border-radius: 3px;
}

.sw.in {
  background: linear-gradient(135deg, #7b5cff, #2ee6c8);
}

.sw.out {
  background: linear-gradient(135deg, #ff6b9d, #ffa45c);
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
  background: #f4f2fe;
  color: #7d76a6;
  font-size: 11.5px;
  font-weight: 600;
}

.bar-head .count {
  font-size: 12px;
  color: var(--ink-3);
}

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
  border-radius: 6px;
  display: flex;
  align-items: center;
  transform-origin: left center;
  animation: grow-x 0.66s var(--ease-out) both;
  box-shadow: 0 6px 14px -10px rgba(30, 22, 80, 0.45);
}

.bar.in {
  background: var(--grad-brand);
}

.bar.out {
  background: var(--grad-accent);
}

.bar-val {
  padding: 0 8px;
  font-size: 11px;
  color: #fff;
  white-space: nowrap;
  text-shadow: 0 1px 1px rgba(0, 0, 0, 0.12);
}

@media (max-width: 980px) {
  .stats-top {
    grid-template-columns: 1fr;
  }
  .donut-card {
    flex-direction: row;
    align-items: center;
    gap: 14px;
  }
  .donut-card .block-title {
    display: none;
  }
  .donut-wrap {
    min-height: 120px;
    flex: none;
    width: 130px;
  }
  .donut {
    width: 120px;
    height: 120px;
  }
  .legend {
    flex-direction: column;
    align-items: flex-start;
    gap: 8px;
    padding: 0;
  }
}

@media (max-width: 560px) {
  .kpis {
    gap: 10px;
  }
  .kpi {
    padding: 13px;
  }
  .kpi .value {
    font-size: 19px;
    letter-spacing: -0.4px;
  }
  .kpi-note {
    display: none;
  }
  .amounts {
    display: inline-flex;
  }
  .bar-val {
    display: none;
  }
}
</style>
