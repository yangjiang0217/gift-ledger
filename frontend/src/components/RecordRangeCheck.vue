<template>
  <el-dialog
    v-if="modelValue"
    :model-value="modelValue"
    class="range-dialog"
    title="条目区间核对"
    width="760px"
    append-to-body
    @update:modelValue="close"
  >
    <p class="lead">
      纸本上是「第几页第几条」，这里就按<strong>发生日期从早到晚</strong>编号（同一天按录入先后），
      填两头的条目序号，把这一段的小计和纸上一行行对。
    </p>

    <div class="picker">
      <span class="tag">第</span>
      <el-input-number autocomplete="off"
        v-model="startNo"
        :min="1"
        :max="99999"
        :controls="false"
        class="no"
        @change="onNoChange"
      />
      <span class="tag">条 到 第</span>
      <el-input-number autocomplete="off"
        v-model="endNo"
        :min="1"
        :max="99999"
        :controls="false"
        class="no"
        @change="onNoChange"
      />
      <span class="tag">条</span>
      <span class="total-hint">当前筛选下共 <b class="num">{{ data.totalNo }}</b> 条</span>
      <div class="quick">
        <el-button size="small" text :disabled="startNo <= 1" @click="prevPage">上一页</el-button>
        <el-button size="small" text :disabled="endNo >= data.totalNo" @click="nextPage">下一页</el-button>
      </div>
    </div>

    <div v-loading="loading" class="body">
      <div class="sum-row">
        <div class="sum">
          <span class="k">本段笔数</span>
          <b class="v num">{{ data.count }}<i>笔</i></b>
        </div>
        <div class="sum in">
          <span class="k">收到</span>
          <b class="v num">¥{{ money(data.inSum) }}<i>{{ data.inCount }} 笔</i></b>
        </div>
        <div class="sum out">
          <span class="k">送出</span>
          <b class="v num">¥{{ money(data.outSum) }}<i>{{ data.outCount }} 笔</i></b>
        </div>
        <div class="sum net">
          <span class="k">净额（收 − 送）</span>
          <b class="v num" :class="netTone">{{ netText }}</b>
        </div>
      </div>

      <p v-if="data.unknownCount" class="unknown">
        这一段里还有 <b>{{ data.unknownCount }}</b> 笔没写金额（实物之类的），小计里按 0 计，核对时对着纸本看一眼。
      </p>

      <div class="detail">
        <div class="d-head">
          <span>序号</span><span>日期</span><span>对象</span><span>事由</span><span>类型</span><span class="right">金额</span>
        </div>
        <div class="d-scroll">
          <div v-for="(r, i) in data.records" :key="r.id" class="d-row">
            <span class="idx num">{{ data.startNo + i }}</span>
            <span class="num">{{ r.recordDate }}</span>
            <span class="who">
              {{ r.contactName || '未指定' }}
              <em v-if="r.contactAddress">{{ r.contactAddress }}</em>
            </span>
            <span class="soft">{{ r.reason || '—' }}</span>
            <span class="soft">{{ r.giftCategory || '—' }}</span>
            <span class="right num" :class="r.direction === '收到' ? 'in' : 'out'">
              {{ r.direction === '收到' ? '收' : '送' }}
              {{ r.amount != null ? '¥' + Number(r.amount).toFixed(2) : '金额不详' }}
            </span>
          </div>
          <el-empty v-if="!loading && !data.records.length" :image-size="60" description="这一段没有记录，换个区间试试" />
        </div>
      </div>
    </div>

    <template #footer>
      <div class="foot">
        <el-button text :disabled="!data.count" @click="copyText">复制这段核对文本</el-button>
        <el-button @click="close(false)">关闭</el-button>
      </div>
    </template>
  </el-dialog>
</template>

<script setup>
import { computed, onUnmounted, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { recordRange } from '../api/record'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  /* 记录页当前的筛选条件，核对只在这批数据里编号 */
  filter: { type: Object, default: () => ({}) }
})
const emit = defineEmits(['update:modelValue'])

const loading = ref(false)
const startNo = ref(1)
const endNo = ref(20)
const data = reactive({
  totalNo: 0,
  startNo: 1,
  endNo: 0,
  count: 0,
  inCount: 0,
  inSum: 0,
  outCount: 0,
  outSum: 0,
  unknownCount: 0,
  records: []
})

/* 改数字就重算，停手 300ms 再请求，避免按上下键时一路刷接口 */
let timer = null
watch([startNo, endNo], () => {
  if (!props.modelValue) return
  if (timer) clearTimeout(timer)
  timer = setTimeout(load, 300)
})
onUnmounted(() => {
  if (timer) clearTimeout(timer)
})

const net = computed(() => Number(data.inSum || 0) - Number(data.outSum || 0))
const netTone = computed(() => (net.value < 0 ? 'out' : net.value > 0 ? 'in' : ''))

/* 负数写成 −¥310.00 而不是 ¥−310.00；减号与统计页、借还页保持一致 */
const netText = computed(() => `${net.value < 0 ? '−' : ''}¥${money(Math.abs(net.value))}`)

function money(v) {
  return Number(v || 0).toFixed(2)
}

/* 段长单独存：翻到最后一段被裁短了（如 7–8），回退时仍按原段长走，不会越退越短 */
const pageSpan = ref(20)
let paging = false

/* 用户手改序号时以新区间长度为段长；翻页与接口回填不算 */
function onNoChange() {
  if (paging) return
  pageSpan.value = Math.max(1, (Number(endNo.value) || 1) - (Number(startNo.value) || 1) + 1)
}

function applyRange(from, to) {
  startNo.value = from
  endNo.value = to
}

function nextPage() {
  if (endNo.value >= data.totalNo) return
  paging = true
  const from = endNo.value + 1
  applyRange(from, from + pageSpan.value - 1)
  setTimeout(() => {
    paging = false
  }, 900)
}

function prevPage() {
  if (startNo.value <= 1) return
  paging = true
  const from = Math.max(1, startNo.value - pageSpan.value)
  applyRange(from, from + pageSpan.value - 1)
  setTimeout(() => {
    paging = false
  }, 900)
}

/* 每次打开都从第一段开始，且把越界的旧区间重置，免得上次填的数字带过来。
   不能只靠 el-dialog 的 open 事件：弹窗是 v-if 挂载的，初始就处于打开状态，open 不一定触发，
   结果就是弹窗打开却一条没查（显示「共 0 条」）。这里直接跟着 modelValue 走。 */
function onOpen() {
  startNo.value = 1
  endNo.value = 20
  load()
}

watch(
  () => props.modelValue,
  (v) => {
    if (v) onOpen()
  }
)

async function load() {
  loading.value = true
  // 记下这次填的序号，跟后端裁完的结果比一比，填反或越界时说一声
  const askedFrom = startNo.value
  const askedTo = endNo.value
  const inPaging = paging
  try {
    const res = await recordRange({
      keyword: props.filter.keyword || '',
      direction: props.filter.direction || '',
      contactId: props.filter.contactId || '',
      /* 页面在人情/借还哪一档，核对就只数那一档，条数才对得上 */
      recordKind: props.filter.recordKind || '',
      startNo: startNo.value,
      endNo: endNo.value
    })
    Object.assign(data, res || {})
    // 后端会把越界的序号裁到有效范围，这里跟着回填，界面上看到的就是实际统计的那一段
    if (data.totalNo) {
      startNo.value = data.startNo
      endNo.value = data.endNo
      // 裁过了就说一声：否则填「21 到 10」只看到 1 笔，容易当成这一段真的只有 1 笔
      if (!inPaging && (askedFrom !== data.startNo || askedTo !== data.endNo)) {
        const tip = askedFrom > askedTo
          ? `起止填反了，按第 ${data.startNo}–${data.endNo} 条核对`
          : `序号超出范围，按第 ${data.startNo}–${data.endNo} 条核对`
        ElMessage.info(tip)
      }
    }
  } finally {
    loading.value = false
  }
}

function close(v = false) {
  emit('update:modelValue', v)
}

/* 复制成纯文本，方便贴到家里群里对账 */
async function copyText() {
  const lines = [
    `人情账本 第 ${data.startNo}–${data.endNo} 条（共 ${data.count} 笔）`,
    `收到 ${data.inCount} 笔 合计 ¥${money(data.inSum)}`,
    `送出 ${data.outCount} 笔 合计 ¥${money(data.outSum)}`,
    `净额 ${netText.value}${data.unknownCount ? `（另有 ${data.unknownCount} 笔金额不详）` : ''}`,
    '—— 明细 ——'
  ]
  data.records.forEach((r, i) => {
    const who = r.contactAddress ? `${r.contactName || '未指定'}（${r.contactAddress}）` : r.contactName || '未指定'
    const amount = r.amount != null ? `¥${Number(r.amount).toFixed(2)}` : '金额不详'
    lines.push(`${data.startNo + i}. ${r.recordDate} ${who} ${r.reason || '未填事由'} ${r.giftCategory || ''} ${r.direction === '收到' ? '收' : '送'} ${amount}`)
  })
  const text = lines.join('\n')
  try {
    await navigator.clipboard.writeText(text)
    ElMessage.success('已复制，粘到聊天里就能对')
  } catch (e) {
    // 浏览器不给剪贴板权限时退回到手动选中
    const ta = document.createElement('textarea')
    ta.value = text
    document.body.appendChild(ta)
    ta.select()
    document.execCommand('copy')
    document.body.removeChild(ta)
    ElMessage.success('已复制，粘到聊天里就能对')
  }
}
</script>

<style scoped>
.lead {
  margin: 0 0 14px;
  font-size: 13px;
  line-height: 1.7;
  color: var(--ink-2);
}

.lead strong {
  color: var(--brand);
}

.picker {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  padding: 10px 12px;
  border-radius: var(--radius-sm);
  background: var(--brand-soft);
}

.picker .tag {
  font-size: 13px;
  color: var(--ink-2);
}

.picker .no {
  width: 74px;
}

.total-hint {
  font-size: 12.5px;
  color: var(--ink-3);
}

.total-hint b {
  color: var(--brand);
}

.picker .quick {
  margin-left: auto;
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 2px;
}

.body {
  margin-top: 14px;
  min-height: 120px;
}

.sum-row {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 10px;
}

.sum {
  padding: 10px 12px;
  border-radius: var(--radius-sm);
  background: var(--line-2);
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.sum .k {
  font-size: 12px;
  color: var(--ink-3);
}

.sum .v {
  font-size: 19px;
  color: var(--ink);
  line-height: 1.2;
}

.sum .v i {
  font-style: normal;
  font-size: 11.5px;
  color: var(--ink-3);
  margin-left: 5px;
}

.sum.in .v { color: #14957f; }
.sum.out .v { color: #e25a86; }

.unknown {
  margin: 10px 0 0;
  font-size: 12.5px;
  color: var(--ink-2);
  background: #fff8ec;
  border-radius: 10px;
  padding: 7px 10px;
}

.unknown b {
  color: #d98324;
}

.detail {
  margin-top: 12px;
  border: 1px solid var(--line);
  border-radius: var(--radius-sm);
  overflow: hidden;
}

.d-head,
.d-row {
  display: grid;
  grid-template-columns: 56px 100px minmax(120px, 1.4fr) minmax(80px, 1fr) 76px 132px;
  gap: 8px;
  align-items: center;
  padding: 9px 12px;
  font-size: 13px;
}

.d-head {
  background: var(--bg);
  color: var(--ink-3);
  font-size: 12px;
  font-weight: 600;
}

.d-scroll {
  max-height: 320px;
  overflow-y: auto;
}

.d-row + .d-row {
  border-top: 1px solid var(--line-2);
}

.d-row .idx {
  color: var(--ink-3);
  font-size: 12px;
}

.d-row .who {
  display: flex;
  flex-direction: column;
  min-width: 0;
  line-height: 1.35;
}

.d-row .who em {
  font-style: normal;
  font-size: 11px;
  color: var(--ink-3);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.d-row .soft {
  color: var(--ink-2);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.right {
  text-align: right;
}

.in { color: #14957f; }
.out { color: #e25a86; }

.foot {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

@media (max-width: 768px) {
  /* 弹层是 append-to-body 渲染的，scoped 的 :deep 命中不了，得用 :global；
     手机上对话框占满一屏高度，滚动只发生在对话框里，别把整页顶得滚动 */
  :global(.range-dialog) {
    width: 92vw !important;
    margin: 5vh auto !important;
    max-height: 90vh;
    display: flex;
    flex-direction: column;
  }
  :global(.range-dialog .el-dialog__body) {
    flex: 1;
    min-height: 0;
    overflow-y: auto;
    overscroll-behavior: contain;
  }
  .d-scroll {
    max-height: none;
    overflow: visible;
  }
  .sum-row {
    grid-template-columns: repeat(2, 1fr);
  }
  .picker .quick {
    margin-left: 0;
    width: 100%;
  }
  .d-head {
    display: none;
  }
  /* 手机上一条记录折成两行：序号 + 对象 + 金额，下面一行日期与事由 */
  .d-row {
    display: flex;
    flex-wrap: wrap;
    align-items: center;
    gap: 3px 8px;
    padding: 10px 12px;
  }
  .d-row .idx {
    order: 1;
    min-width: 22px;
  }
  .d-row .who {
    order: 2;
    flex: 1 1 auto;
  }
  .d-row .right {
    order: 3;
    margin-left: auto;
    white-space: nowrap;
  }
  .d-row > span:nth-child(2) {
    order: 4;
    font-size: 11.5px;
    color: var(--ink-3);
  }
  .d-row .soft {
    order: 5;
    font-size: 11.5px;
    color: var(--ink-3);
  }
}
</style>
