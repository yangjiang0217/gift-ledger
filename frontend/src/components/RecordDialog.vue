<template>
  <el-dialog
    :model-value="modelValue"
    class="record-dialog"
    width="480px"
    :show-close="false"
    :close-on-press-escape="false"
    @open="onOpen"
  >
    <!-- 关窗自己接管：Element 自带的 × 和 Esc 在这个版本里不会回传 modelValue -->
    <template #header>
      <div class="dlg-head">
        <span class="dlg-head-t">{{ dialogTitle }}</span>
        <button type="button" class="dlg-x" aria-label="关闭此对话框" @click="closeSelf">✕</button>
      </div>
    </template>
    <el-form :model="form" label-width="80px">
      <!-- 亲友间的钱和人情的礼是两套账：这里选一次，录入字段跟着变 -->
      <div v-if="!form.id" class="kind-switch">
        <button type="button" :class="{ on: isGift }" @click="switchKind('gift')">人情往来</button>
        <button type="button" :class="{ on: !isGift }" @click="switchKind('debt')">借还</button>
      </div>
      <div v-else class="kind-lock">
        类型：<b>{{ isGift ? '人情往来' : '借还' }}</b>
        <span>记错了请作废这一笔再重新记</span>
      </div>

      <el-form-item label="往来对象">
        <div class="pick-row">
          <el-select
            ref="contactSel"
            v-model="form.contactId"
            class="pick-sel"
            placeholder="搜姓名或地址，攒得再多也找得到"
            filterable
            remote
            :remote-method="searchContacts"
            :loading="contactLoading"
            @change="onContactPicked"
            @visible-change="onContactDropdown"
          >
            <el-option v-for="c in contacts" :key="c.id" :label="contactLabel(c)" :value="c.id" />
            <template #empty>
              <div class="sel-empty">没找到就直接新建，不用离开这一笔</div>
            </template>
          </el-select>
          <el-button class="pick-new" @click="openQuickContact">＋ 新建</el-button>
        </div>
      </el-form-item>
      <el-form-item label="日期">
        <el-date-picker v-model="form.recordDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
      </el-form-item>
      <el-form-item v-if="isGift" label="方向">
        <el-radio-group v-model="form.direction">
          <el-radio value="收到">收到</el-radio>
          <el-radio value="送出">送出</el-radio>
        </el-radio-group>
      </el-form-item>

      <!-- 借还只分四类，不再有“收到/送出”，免得同一个意思两种说法 -->
      <el-form-item v-else label="类型">
        <div class="debt-types">
          <button
            v-for="t in debtTypes"
            :key="t.value"
            type="button"
            class="debt-type"
            :class="[t.tone, { on: form.debtSubType === t.value }]"
            @click="form.debtSubType = t.value"
          >
            <b>{{ t.label }}</b>
            <em>{{ t.hint }}</em>
          </button>
        </div>
      </el-form-item>
      <el-form-item v-if="isGift" label="事由">
        <div class="reason-wrap">
          <el-input autocomplete="off" v-model="form.reason" maxlength="50" show-word-limit placeholder="结婚 / 满月 / 乔迁 / 生日 / 丧事" />
          <div class="quick-reasons">
            <button
              v-for="r in reasonPresets"
              :key="r"
              type="button"
              class="chip sm"
              :class="{ on: form.reason === r }"
              @click="form.reason = r"
            >
              {{ r }}
            </button>
          </div>
        </div>
      </el-form-item>
      <el-form-item v-if="isGift" label="礼品">
        <el-select v-model="form.giftCategory" placeholder="选择类型" style="width: 100%">
          <el-option label="现金" value="现金" />
          <el-option label="微信" value="微信" />
          <el-option label="实物" value="实物" />
          <el-option label="烟酒" value="烟酒" />
          <el-option label="请客" value="请客" />
          <el-option label="其他" value="其他" />
        </el-select>
      </el-form-item>
      <el-form-item label="金额">
        <div class="amount-wrap">
          <el-input-number autocomplete="off"
            v-model="form.amount"
            :precision="2"
            :min="0"
            :max="9999999999.99"
            style="width: 100%"
            :placeholder="isGift ? '不清楚可以留空' : '借还的金额要填'"
          />
          <div class="quick-amounts">
            <button v-for="v in amountPresets" :key="v" type="button" class="chip sm" @click="form.amount = v">
              {{ v }}
            </button>
            <button
              v-if="isGift"
              type="button"
              class="chip sm ghost"
              :class="{ on: form.amount == null }"
              title="送的是物品、价钱不清楚时选这个"
              @click="form.amount = null"
            >
              价格不详
            </button>
          </div>
          <div v-if="isGift && form.amount == null" class="form-tip">
            留空即记为“金额不详”，只记东西不记价，合计里不会算成 0 元
          </div>
          <div v-if="!isGift" class="form-tip">
            借还只记金额：钱借出去多少、还回来多少，各记一条，余额自动轧
          </div>
        </div>
      </el-form-item>
      <el-form-item v-if="isGift" label="明细">
        <el-input autocomplete="off" v-model="form.giftContent" maxlength="200" placeholder="物品名称 / 说明" />
      </el-form-item>
      <el-form-item label="备注">
        <el-input autocomplete="off" v-model="form.remark" type="textarea" :rows="2" maxlength="500" show-word-limit />
      </el-form-item>
    </el-form>
    <template #footer>
      <div class="dlg-foot">
        <span v-if="!form.id && sessionCount > 0" class="cnt">
          本次已录 <b>{{ sessionCount }}</b> 条 · 下一条按「{{ isGift ? form.direction : debtLabel(form.debtSubType) }}」记
        </span>
        <span class="grow"></span>
        <!-- 新增时这个按钮只关不存，写「完成」会让人以为存下了，统一叫「取消」 -->
        <el-button @click="closeSelf">取消</el-button>
        <el-button v-if="!form.id" type="primary" :loading="saving" @click="onSave">
          保存并下一条
        </el-button>
        <el-button v-else type="primary" :loading="saving" :disabled="!dirty" @click="onSave">保存</el-button>
      </div>
    </template>
  </el-dialog>

  <!-- 记账当口就能补建档：对象常常是第一次往来 -->
  <el-dialog
    v-if="newContactVisible"
    :model-value="true"
    title="新建往来对象"
    width="400px"
    append-to-body
    class="quick-contact"
    @update:modelValue="closeQuickContact"
  >
    <el-form :model="newContact" label-width="60px">
      <el-form-item label="姓名">
        <el-input autocomplete="off" v-model="newContact.name" maxlength="50" placeholder="如：张三" />
      </el-form-item>
      <el-form-item label="地址">
        <el-input autocomplete="off" v-model="newContact.address" maxlength="200" placeholder="如：幸福小区 3-2-501" />
        <div class="form-tip">重名时必填，用来区分是哪一位</div>
      </el-form-item>
      <el-form-item label="备注">
        <el-input autocomplete="off" v-model="newContact.remark" maxlength="500" placeholder="选填，如：大舅" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="closeQuickContact">取消</el-button>
      <el-button type="primary" :loading="newContactSaving" @click="onSaveQuickContact">保存并选中</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { computed, reactive, ref, nextTick, onMounted, onUnmounted } from 'vue'
import { ElMessage } from 'element-plus'
import { createRecord, updateRecord } from '../api/record'
import { contactOptions, createContact, getContact } from '../api/contact'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  /* 传了记录就是编辑，不传就是新记一笔 */
  record: { type: Object, default: null },
  defaultContactId: { type: [Number, String], default: null },
  /* 从借还页点记账时直接进借还模式，不用再切一次 */
  defaultKind: { type: String, default: 'gift' }
})
const emit = defineEmits(['update:modelValue', 'saved'])

/* 关闭统一走这里：自己改父级的 visible，不依赖 el-dialog 的关闭回调 */
function closeSelf() {
  emit('update:modelValue', false)
}

/* Esc 也自己听：Element 的 Esc 关闭同样回传不到父级 */
function onKeydown(e) {
  if (e.key !== 'Escape' || !props.modelValue) return
  if (newContactVisible.value) {
    closeQuickContact()
    return
  }
  closeSelf()
}
onMounted(() => {
  window.addEventListener('keydown', onKeydown)
  // v-if 挂载时 el-dialog 的 open 事件不会再发，这里补一次初始化
  if (props.modelValue) onOpen()
})
onUnmounted(() => window.removeEventListener('keydown', onKeydown))

const saving = ref(false)
/* 连续录入：一轮下来记了几条，关窗清零 */
const sessionCount = ref(0)
const contactSel = ref(null)
const contacts = ref([])
/* 编辑已有记录时，这条记录的对象不一定落在首页 20 个候选里，单独留住它 */
const fixedContact = ref(null)
const contactLoading = ref(false)
const contactKeyword = ref('')
let contactTimer = null

const amountPresets = [200, 300, 500, 800, 1000]
/* 人情往来就那几件事，点一下比手打快 */
const reasonPresets = ['结婚', '满月', '乔迁', '生日', '升学', '丧事', '请客', '过节']

/* 借还四类：借出/收回算他欠我，借入/偿还算我欠他 */
const debtTypes = [
  { value: 'lend', label: '借出', hint: '我借给他', tone: 'in' },
  { value: 'collect', label: '收回', hint: '他还给我', tone: 'in' },
  { value: 'borrow', label: '借入', hint: '他借给我', tone: 'out' },
  { value: 'repay', label: '偿还', hint: '我还给他', tone: 'out' }
]

const form = reactive({
  id: null,
  recordKind: 'gift',
  debtSubType: '',
  contactId: null,
  recordDate: '',
  reason: '',
  giftCategory: '',
  amount: null,
  giftContent: '',
  direction: '收到',
  remark: '',
  version: null
})

const isGift = computed(() => form.recordKind !== 'debt')
const dialogTitle = computed(() =>
  form.id ? (isGift.value ? '编辑往来' : '编辑借还') : isGift.value ? '记一笔' : '记一笔借还'
)

/* 打开编辑时表单一模一样的快照：用它判断"到底改没改"，没改就把保存按钮置灰，
   免得点一次保存、后端什么也没变、日志里却多一条 */
const origin = ref(null)
function snapshot() {
  return {
    contactId: form.contactId == null ? '' : String(form.contactId),
    recordDate: form.recordDate || '',
    debtSubType: form.debtSubType || '',
    direction: form.direction || '',
    reason: (form.reason || '').trim(),
    giftCategory: (form.giftCategory || '').trim(),
    // 金额按数值比："700" 与 "700.00" 是同一次金额，不该算改动
    amount: form.amount == null || form.amount === '' ? '' : String(Number(form.amount)),
    giftContent: (form.giftContent || '').trim(),
    remark: (form.remark || '').trim()
  }
}
const dirty = computed(() => {
  if (!form.id || !origin.value) return true
  const now = snapshot()
  return Object.keys(origin.value).some((k) => now[k] !== origin.value[k])
})

function debtLabel(sub) {
  const t = debtTypes.find((x) => x.value === sub)
  return t ? t.label : '借还'
}

/* 换类型时把另一套字段清掉，免得残留脏数据混进统计 */
function switchKind(kind) {
  if (form.recordKind === kind) return
  form.recordKind = kind
  if (kind === 'debt') {
    form.debtSubType = form.debtSubType || 'lend'
  } else {
    form.debtSubType = ''
    form.direction = form.direction || '收到'
  }
}

function contactLabel(c) {
  return c.address ? `${c.name} · ${c.address}` : c.name
}

/* 下拉已经拉过的关键字，避免每次点开都重复拉同一份候选 */
const listedKeyword = ref(null)

/* 对象上千个时不能一次拉全量，输入关键字（姓名或地址）再远程检索 */
async function searchContacts(kw) {
  contactKeyword.value = kw || ''
  if (contactTimer) clearTimeout(contactTimer)
  contactLoading.value = true
  contactTimer = setTimeout(async () => {
    try {
      let list = await contactOptions(kw || '', 20)
      if (fixedContact.value && !list.some((c) => c.id === fixedContact.value.id)) {
        list = [fixedContact.value, ...list]
      }
      contacts.value = list
      listedKeyword.value = contactKeyword.value
    } catch (e) {
      contacts.value = fixedContact.value ? [fixedContact.value] : []
    } finally {
      contactLoading.value = false
    }
  }, 220)
}

/* 只有真的要换对象时才去拉候选：编辑这一笔只认它自己的对象，不额外问 20 个 */
function onContactDropdown(open) {
  if (!open) return
  if (listedKeyword.value === contactKeyword.value) return
  searchContacts(contactKeyword.value)
}

/* 记账基本都是当场记，日期默认今天 */
function today() {
  const d = new Date()
  const p = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`
}

function onOpen() {
  const kind = props.record ? props.record.recordKind || 'gift' : props.defaultKind || 'gift'
  const base = {
    id: null,
    recordKind: kind,
    debtSubType: kind === 'debt' ? 'lend' : '',
    contactId: props.defaultContactId ? Number(props.defaultContactId) : null,
    recordDate: today(),
    reason: '',
    giftCategory: '',
    amount: null,
    giftContent: '',
    direction: '收到',
    remark: '',
    version: null
  }
  Object.assign(form, props.record ? { ...base, ...props.record } : base)
  contacts.value = []
  contactKeyword.value = ''
  listedKeyword.value = null
  /* 编辑时先把这条记录自带的对象名/地址塞进候选，免得下拉框回显成一串 ID */
  fixedContact.value =
    props.record && props.record.contactId
      ? {
          id: props.record.contactId,
          name: props.record.contactName || '未命名对象',
          address: props.record.contactAddress || ''
        }
      : null
  /* 编辑这一笔只需要它自己的对象：候选里先只放它，等用户点开下拉再拉其余候选 */
  if (fixedContact.value) {
    contacts.value = [fixedContact.value]
    listedKeyword.value = contactKeyword.value
  } else if (form.contactId) {
    loadOneContact(form.contactId)
  }
  sessionCount.value = 0
  // 表单填好后立刻留一份快照，供保存按钮判断有没有真改动
  origin.value = form.id ? snapshot() : null
}

/* 新建时若已经指到某个对象（对象页点「记一笔」），按 id 只取这一位 */
async function loadOneContact(id) {
  try {
    const c = await getContact(id)
    if (c) {
      contacts.value = [c]
      fixedContact.value = { id: c.id, name: c.name, address: c.address || '' }
    }
  } catch (e) {
    /* 取不到就等用户自己搜 */
  }
}

/* 记账时遇到新对象：就在这一笔里建档，姓名默认取刚才搜的词 */
const newContactVisible = ref(false)
const newContactSaving = ref(false)
const newContact = reactive({ name: '', address: '', remark: '' })

function openQuickContact() {
  Object.assign(newContact, { name: contactKeyword.value || '', address: '', remark: '' })
  newContactVisible.value = true
}

function closeQuickContact() {
  newContactVisible.value = false
}

async function onSaveQuickContact() {
  if (!newContact.name || !newContact.name.trim()) {
    ElMessage.warning('请先填姓名')
    return
  }
  newContactSaving.value = true
  try {
    const payload = {
      name: newContact.name.trim(),
      address: newContact.address || '',
      remark: newContact.remark || ''
    }
    // 真实后端只回新建的 id，演示层回整条对象，两种都要认，否则提示里会是 undefined
    const ret = await createContact(payload)
    const created = ret && typeof ret === 'object' && ret.id ? ret : { id: ret, ...payload, status: 1 }
    contacts.value = [created, ...contacts.value.filter((c) => c.id !== created.id)]
    form.contactId = created.id
    closeQuickContact()
    ElMessage.success(`已建档并选中「${created.name}」`)
  } catch (e) {
    // 同名未填地址、同名同地址等冲突由后端返回原因，拦截器已提示
  } finally {
    newContactSaving.value = false
  }
}

/* 对象已挪到表单最上面，选完只是第一步，后面还有日期、事由、金额要填；
   这里不再把焦点抢到「保存并下一条」，免得顺手回车保存掉半张表单 */
function onContactPicked() {
  // 无需额外动作：表单本身会保持用户当前焦点位置
}

async function onSave() {
  // 编辑时一个字都没改：直接关窗，不发请求（后端也会拦，这里先省掉一次往返）
  if (form.id && !dirty.value) {
    ElMessage.info('没有改动')
    emit('update:modelValue', false)
    return
  }
  if (!form.contactId) {
    ElMessage.warning('请选择往来对象')
    return
  }
  if (!form.recordDate) {
    ElMessage.warning('请选择日期')
    return
  }
  if (!isGift.value) {
    if (!form.debtSubType) {
      ElMessage.warning('请选择借还类型')
      return
    }
    if (form.amount == null || form.amount === '') {
      ElMessage.warning('借还的金额要填')
      return
    }
  } else if (!form.direction) {
    ElMessage.warning('请选择方向')
    return
  }
  saving.value = true
  try {
    if (form.id) {
      await updateRecord(form)
      ElMessage.success('保存成功')
      emit('update:modelValue', false)
      emit('saved')
      return
    }

    /* 连续录入：照纸本一条条念，日期和类型留着，其余清空等下一条 */
    await createRecord(form)
    sessionCount.value += 1
    const keepDate = form.recordDate
    const keepDirection = form.direction
    const keepKind = form.recordKind
    const keepSubType = form.debtSubType
    Object.assign(form, {
      id: null,
      recordKind: keepKind,
      debtSubType: keepSubType,
      contactId: null,
      recordDate: keepDate,
      reason: '',
      giftCategory: '',
      amount: null,
      giftContent: '',
      direction: keepDirection,
      remark: '',
      version: null
    })
    ElMessage.success(`已记下第 ${sessionCount.value} 条`)
    emit('saved')
    /* 下一条重新选对象：候选清空，等点开下拉再拉 */
    fixedContact.value = null
    contacts.value = []
    contactKeyword.value = ''
    listedKeyword.value = null
    await nextTick()
    contactSel.value?.focus?.()
  } finally {
    saving.value = false
  }
}
</script>

<style scoped>
/* 自绘的弹窗标题栏：左边标题、右边关窗 */
.dlg-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.dlg-head-t {
  font-weight: 650;
  font-size: 16px;
  color: var(--text-1, #221a3d);
}

.dlg-x {
  width: 28px;
  height: 28px;
  border: 0;
  border-radius: 8px;
  background: transparent;
  color: var(--text-3, #8b86a3);
  font-size: 14px;
  line-height: 1;
  cursor: pointer;
  transition: background 0.16s, color 0.16s;
}

.dlg-x:hover {
  background: var(--brand-soft, #efeafd);
  color: var(--brand, #6c5ce7);
}

.reason-wrap,
.amount-wrap {
  width: 100%;
}

/* 人情 / 借还 两个账本，顶部一个分段开关 */
.kind-switch {
  display: flex;
  gap: 6px;
  padding: 4px;
  margin: 0 0 14px;
  background: var(--brand-soft);
  border-radius: 12px;
}

.kind-switch button {
  flex: 1;
  padding: 8px 0;
  border: 0;
  border-radius: 9px;
  background: transparent;
  color: var(--ink-2);
  font-size: 13.5px;
  font-weight: 600;
  cursor: pointer;
  transition: background 0.18s, color 0.18s, box-shadow 0.18s;
}

.kind-switch button.on {
  background: #fff;
  color: var(--brand);
  box-shadow: 0 4px 12px -6px rgba(108, 92, 231, 0.45);
}

/* 编辑时类型已定死，只读展示，并说明记错的处理方式 */
.kind-lock {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 6px 12px;
  margin: 0 0 14px;
  background: var(--brand-soft);
  border-radius: 10px;
  font-size: 13px;
  color: var(--ink-2);
}

.kind-lock b {
  color: var(--brand);
  font-weight: 600;
}

.kind-lock span {
  margin-left: auto;
  font-size: 12px;
  color: var(--ink-3);
}

/* 借还四类：做成四张卡，副标题写清楚钱往哪边走 */
.debt-types {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
  width: 100%;
}

.debt-type {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 9px 10px;
  border: 1px solid var(--line);
  border-radius: 11px;
  background: #fff;
  text-align: left;
  cursor: pointer;
  transition: border-color 0.16s, background 0.16s;
}

.debt-type b {
  font-size: 13.5px;
  color: var(--ink-1);
  font-weight: 600;
}

.debt-type em {
  font-style: normal;
  font-size: 11.5px;
  color: var(--ink-3);
}

.debt-type.on {
  border-color: var(--brand);
  background: var(--brand-soft);
}

.debt-type.on b {
  color: var(--brand);
}

.quick-reasons,
.quick-amounts {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 6px;
}

.chip.sm {
  padding: 3px 10px;
  border-radius: 999px;
  border: 1px solid var(--line);
  background: #fff;
  color: var(--ink-2);
  font-size: 12px;
  line-height: 1.6;
  cursor: pointer;
}

.chip.sm:hover {
  border-color: var(--brand);
  color: var(--brand);
}

.chip.sm.on {
  border-color: var(--brand);
  background: var(--brand-soft);
  color: var(--brand);
}

.chip.ghost {
  color: var(--ink-3);
}

.pick-row {
  display: flex;
  gap: 8px;
  width: 100%;
}

.pick-sel {
  flex: 1;
  min-width: 0;
}

.pick-new {
  flex: none;
}

.sel-empty {
  padding: 10px 12px;
  font-size: 12.5px;
  color: var(--ink-3);
}

.form-tip {
  margin-top: 4px;
  font-size: 12px;
  color: var(--ink-3);
  line-height: 1.5;
}

.dlg-foot {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
}

.dlg-foot .grow {
  flex: 1;
}

.dlg-foot .el-button + .el-button {
  margin-left: 0;
}

.dlg-foot .cnt {
  font-size: 12.5px;
  color: var(--ink-3);
  white-space: nowrap;
}

.dlg-foot .cnt b {
  color: var(--brand);
  font-size: 14px;
  margin: 0 2px;
}

@media (max-width: 768px) {
  /* 手机上把新建并排放会把下拉挤窄，改成下拉满宽、按钮整行更好点 */
  .pick-row {
    flex-wrap: wrap;
  }
  .pick-sel {
    flex: 1 1 100%;
  }
  .pick-new {
    flex: 1 1 100%;
  }

  /* 计数单独一行，两个按钮平分下一行，手指好点 */
  .dlg-foot {
    flex-wrap: wrap;
  }
  .dlg-foot .grow {
    display: none;
  }
  .dlg-foot .cnt {
    flex: 1 1 100%;
    margin-bottom: 2px;
  }
  .dlg-foot .el-button {
    flex: 1;
  }
}

/* 手机上的弹层是底部抽屉，整层自己要滚。把底栏钉在抽屉底部，
   录一条就能直接点「保存并下一条」，不用每次滑到底 */
@media (max-width: 768px) {
  :global(.record-dialog .el-dialog__footer) {
    position: sticky;
    bottom: 0;
    z-index: 2;
    padding: 12px 0 calc(10px + env(safe-area-inset-bottom));
    background: #fff;
    box-shadow: 0 -10px 22px -14px rgba(30, 22, 80, 0.28);
  }
}
</style>
