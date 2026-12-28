<template>
  <div class="list-pager">
    <!-- 桌面：照旧用 Element 的完整分页（条数 + 页码 + 前后箭头） -->
    <el-pagination
      class="only-desk"
      :current-page="pageNum"
      :page-size="pageSize"
      :page-sizes="pageSizes"
      :total="total"
      :layout="layout"
      background
      @update:current-page="onPage"
      @update:page-size="onSize"
    />

    <!-- 手机：页码一多横着放不下，收成「上一页 · 第 x/y 页 · 下一页」；点中间能直接跳页 -->
    <div class="only-mob mini-pager">
      <button type="button" class="pg-btn" :disabled="pageNum <= 1" @click="onPage(pageNum - 1)">
        上一页
      </button>
      <button type="button" class="pg-now" @click="jumpOpen = true">
        第 <b class="num">{{ pageNum }}</b> / {{ totalPages }} 页
        <svg class="pg-caret" viewBox="0 0 12 12" aria-hidden="true">
          <path d="M2.5 4.5 6 8l3.5-3.5" fill="none" stroke="currentColor" stroke-width="1.4" stroke-linecap="round" stroke-linejoin="round" />
        </svg>
      </button>
      <button
        type="button"
        class="pg-btn"
        :disabled="pageNum >= totalPages"
        @click="onPage(pageNum + 1)"
      >
        下一页
      </button>
    </div>

    <!-- 跳页面板：页码多的时候翻页太累，直接点目标页；页数再多也只在面板里滚 -->
    <Teleport to="body">
      <div v-if="jumpOpen" class="pg-mask" @click.self="jumpOpen = false">
        <div class="pg-sheet">
          <div class="pg-sheet-head">
            <span>跳到第几页</span>
            <em class="num">共 {{ totalPages }} 页</em>
            <button type="button" class="pg-sheet-x" aria-label="关闭" @click="jumpOpen = false">✕</button>
          </div>
          <div class="pg-sheet-grid">
            <button
              v-for="p in totalPages"
              :key="p"
              type="button"
              class="pg-cell num"
              :class="{ on: p === pageNum }"
              @click="pick(p)"
            >
              {{ p }}
            </button>
          </div>
        </div>
      </div>
    </Teleport>
  </div>
</template>

<script setup>
import { computed, ref } from 'vue'

const props = defineProps({
  total: { type: Number, default: 0 },
  pageNum: { type: Number, default: 1 },
  pageSize: { type: Number, default: 20 },
  pageSizes: { type: Array, default: () => [10, 20, 50] },
  layout: { type: String, default: 'sizes, prev, pager, next' },
})

const emit = defineEmits(['update:pageNum', 'update:pageSize', 'current-change', 'size-change'])

const totalPages = computed(() => Math.max(1, Math.ceil(props.total / props.pageSize)))

/* 手机上点中间的页码打开跳页面板 */
const jumpOpen = ref(false)

/* 翻页统一在这里夹住边界，越界直接不动 */
function onPage(p) {
  const next = Math.min(Math.max(1, p), totalPages.value)
  if (next === props.pageNum) return
  emit('update:pageNum', next)
  emit('current-change', next)
}

function pick(p) {
  jumpOpen.value = false
  onPage(p)
}

function onSize(size) {
  emit('update:pageSize', size)
  emit('size-change', size)
}
</script>

<style scoped>
.list-pager {
  display: flex;
  justify-content: flex-end;
}

.only-mob {
  display: none;
}

@media (max-width: 768px) {
  .only-desk {
    display: none;
  }

  .list-pager {
    width: 100%;
  }

  .mini-pager {
    display: flex;
    align-items: center;
    gap: 10px;
    width: 100%;
  }

  .pg-btn {
    flex: none;
    min-width: 74px;
    height: 34px;
    padding: 0 12px;
    border-radius: 10px;
    border: 1px solid var(--line);
    background: var(--panel);
    color: var(--ink-2);
    font-size: 13px;
    line-height: 1;
  }

  .pg-btn:active {
    background: var(--line-2);
  }

  .pg-btn:disabled {
    opacity: 0.42;
  }

  .pg-now {
    flex: 1;
    display: inline-flex;
    align-items: center;
    justify-content: center;
    gap: 3px;
    height: 34px;
    padding: 0 6px;
    border: 0;
    background: none;
    color: var(--ink-2);
    font-size: 12.5px;
    line-height: 1.25;
    white-space: nowrap;
  }

  .pg-now:active {
    opacity: 0.6;
  }

  .pg-caret {
    width: 12px;
    height: 12px;
    margin-top: 1px;
    color: var(--ink-3);
  }

  .pg-now b {
    color: var(--ink);
    font-size: 14px;
  }
}

/* 跳页面板挂到 body 上，不受页面各层 z-index 影响 */
.pg-mask {
  position: fixed;
  inset: 0;
  z-index: 3000;
  display: flex;
  align-items: flex-end;
  justify-content: center;
  background: rgba(24, 20, 50, 0.34);
}

.pg-sheet {
  width: 100%;
  max-width: 520px;
  padding: 12px 14px calc(16px + env(safe-area-inset-bottom));
  border-radius: 16px 16px 0 0;
  background: var(--panel, #fff);
  box-shadow: 0 -12px 30px -18px rgba(30, 24, 80, 0.5);
}

.pg-sheet-head {
  display: flex;
  align-items: baseline;
  gap: 8px;
  margin-bottom: 10px;
  font-size: 14px;
  color: var(--ink);
}

.pg-sheet-head em {
  font-style: normal;
  font-size: 12px;
  color: var(--ink-3);
}

.pg-sheet-x {
  margin-left: auto;
  padding: 2px 4px;
  border: 0;
  background: none;
  color: var(--ink-3);
  font-size: 15px;
  line-height: 1;
}

.pg-sheet-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(46px, 1fr));
  gap: 8px;
  max-height: 46vh;
  overflow-y: auto;
  overscroll-behavior: contain;
  padding-bottom: 2px;
}

.pg-cell {
  height: 38px;
  border-radius: 10px;
  border: 1px solid var(--line);
  background: var(--panel);
  color: var(--ink-2);
  font-size: 13.5px;
  line-height: 1;
}

.pg-cell.on {
  border-color: transparent;
  background: var(--grad-brand);
  color: #fff;
  font-weight: 600;
}

</style>
