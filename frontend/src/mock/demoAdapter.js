/**
 * 演示模式数据层（仅在 VITE_DEMO=1 构建时启用）
 *
 * 用途：静态托管（无后端）环境下，让界面可以完整点击、录入、统计、备份下载。
 * 数据保存在浏览器 localStorage，刷新后保留；清理浏览器数据即恢复初始示例数据。
 * 生产构建（默认）不启用，请求仍走真实后端 /api。
 */

export const DEMO_MODE = import.meta.env.VITE_DEMO === '1'

const DB_KEY = 'gift_ledger_demo_db_v7'

// 初始账号：演示时小姨先处于停用状态，方便看停用后的样子
const DEFAULT_USERS = [
  { id: 1, username: 'admin', password: 'admin123', realName: '爸爸', role: 'admin', status: 1, avatar: 'g1' },
  { id: 2, username: 'luru', password: 'luru123456', realName: '妈妈', role: 'normal', status: 1, avatar: 'g3' },
  // 小姨这个账号先停用，进来就能看到停用状态长什么样
  { id: 3, username: 'zhidu', password: 'zhidu123456', realName: '小姨', role: 'viewer', status: 1, avatar: 'g6' }
]

/* 种子日志的时间按“今天”生成，看起来才像刚用过 */
function seedTime(minusMinutes) {
  const d = new Date(Date.now() - minusMinutes * 60000)
  const pad = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`
}

function seedDb() {
  return {
    // 姓名会重名，用地址区分：这里刻意放了两个「张三」
    contacts: [
      { id: 1, name: '张三', address: '幸福小区 3-2-501', remark: '大舅', status: 1 },
      { id: 2, name: '李四', address: '光明路 12 号 2 单元', remark: '老同事', status: 1 },
      { id: 3, name: '王五', address: '金山花园 9-1-302', remark: '邻居', status: 1 },
      { id: 4, name: '张三', address: '南湖新村 6-3-101', remark: '表哥，与上面同名', status: 1 },
      { id: 5, name: '赵六', address: '城西公寓 A 座 1801', remark: '', status: 1 }
    ],
    records: [
      // 借还：亲友之间不算利息、也不逐笔配对，只记四类流水
      { id: 15, contactId: 1, recordKind: 'debt', debtSubType: 'lend', recordDate: '2026-08-10', reason: '', giftCategory: '', amount: 2000, giftContent: '', direction: '', remark: '装修周转', status: 1 },
      { id: 16, contactId: 1, recordKind: 'debt', debtSubType: 'collect', recordDate: '2026-10-10', reason: '', giftCategory: '', amount: 500, giftContent: '', direction: '', remark: '先还一部分', status: 1 },
      { id: 17, contactId: 2, recordKind: 'debt', debtSubType: 'borrow', recordDate: '2026-09-01', reason: '', giftCategory: '', amount: 1000, giftContent: '', direction: '', remark: '临时周转', status: 1 },
      { id: 18, contactId: 2, recordKind: 'debt', debtSubType: 'repay', recordDate: '2026-11-01', reason: '', giftCategory: '', amount: 300, giftContent: '', direction: '', remark: '', status: 1 },
      { id: 8, contactId: 2, recordDate: '2026-12-20', reason: '请客', giftCategory: '请客', amount: 260, giftContent: '家庭聚餐', direction: '送出', remark: '', status: 1 },
      { id: 7, contactId: 4, recordDate: '2026-12-12', reason: '生日', giftCategory: '烟酒', amount: 450, giftContent: '两瓶酒', direction: '收到', remark: '南湖新村那位张三', status: 1 },
      { id: 6, contactId: 3, recordDate: '2026-12-05', reason: '乔迁', giftCategory: '实物', amount: 300, giftContent: '四件套', direction: '送出', remark: '', status: 1 },
      { id: 5, contactId: 5, recordDate: '2026-11-18', reason: '满月', giftCategory: '现金', amount: 500, giftContent: '红包', direction: '送出', remark: '赵六家孩子满月', status: 1 },
      { id: 4, contactId: 1, recordDate: '2026-11-02', reason: '结婚', giftCategory: '现金', amount: 800, giftContent: '红包', direction: '收到', remark: '幸福小区那位张三', status: 1 },
      { id: 3, contactId: 1, recordDate: '2026-10-06', reason: '中秋', giftCategory: '礼品', amount: 200, giftContent: '月饼两盒', direction: '送出', remark: '', status: 1 },
      { id: 14, contactId: 2, recordDate: '2026-12-24', reason: '过节', giftCategory: '微信', amount: 200, giftContent: '微信红包', direction: '收到', remark: '', status: 1 },
      // 放两条去年的，按年汇总才有对比
      { id: 2, contactId: 3, recordDate: '2025-10-01', reason: '过节', giftCategory: '礼品', amount: 300, giftContent: '大闸蟹券', direction: '收到', remark: '', status: 1 },
      { id: 1, contactId: 5, recordDate: '2025-05-20', reason: '结婚', giftCategory: '现金', amount: 600, giftContent: '红包', direction: '送出', remark: '赵六结婚', status: 1 }
    ],
    // 账号跟着库一起存，停用状态刷新后还在
    users: DEFAULT_USERS.map((u) => ({ ...u })),
    // 操作日志：演示版把写操作、登录、导出、备份都记在这里
    // 业务日志按「主键编号 + 逐字段旧→新」写，与真库一致；登录类只进「登录记录」标签
    logs: [
      { id: 8, userId: 1, username: 'admin', realName: '爸爸', action: 'AUTH_LOGIN', targetType: 'AUTH', targetId: 1, detail: '登录成功', ip: '本机浏览器', result: 1, createdAt: seedTime(0) },
      { id: 7, userId: 1, username: 'admin', realName: '爸爸', action: 'CONTACT_UPDATE', targetType: 'CONTACT', targetId: 2, detail: '对象#2 李四（光明路 12 号 2 单元） 修改：地址 光明路 12 号 → 光明路 12 号 2 单元', ip: '本机浏览器', result: 1, createdAt: seedTime(35) },
      { id: 6, userId: 1, username: 'admin', realName: '爸爸', action: 'RECORD_UPDATE', targetType: 'RECORD', targetId: 15, detail: '记录#15 对象#1 张三（幸福小区 3-2-501） 2026-08-10 修改：金额 ¥1800 → ¥2000', ip: '本机浏览器', result: 1, createdAt: seedTime(120) },
      { id: 5, userId: 1, username: 'admin', realName: '爸爸', action: 'RECORD_CREATE', targetType: 'RECORD', targetId: 14, detail: '记录#14 对象#2 李四（光明路 12 号 2 单元） 过节·微信 ¥200（2026-12-24）', ip: '本机浏览器', result: 1, createdAt: seedTime(300) },
      { id: 4, userId: 1, username: 'admin', realName: '爸爸', action: 'AUTH_LOGIN_LOCK', targetType: 'AUTH', targetId: 2, detail: '连续失败 5 次，锁定期间仍尝试登录（已拒绝）：luru', ip: '172.17.0.1', result: 0, createdAt: seedTime(480) },
      { id: 3, userId: 1, username: 'admin', realName: '爸爸', action: 'CONTACT_CREATE', targetType: 'CONTACT', targetId: 5, detail: '对象#5 赵六（城西公寓 A 座 1801）', ip: '本机浏览器', result: 1, createdAt: seedTime(900) },
      { id: 2, userId: 1, username: 'admin', realName: '爸爸', action: 'RECORD_EXPORT', targetType: 'RECORD', targetId: 0, detail: '导出往来记录 13 条', ip: '本机浏览器', result: 1, createdAt: seedTime(1500) },
      { id: 1, userId: 0, username: '', realName: '', action: 'AUTH_LOGIN_FAIL', targetType: 'AUTH', targetId: 0, detail: '账号或密码错误：luru', ip: '172.17.0.1', result: 0, createdAt: seedTime(1520) }
    ],
    seq: { contact: 6, record: 19, user: 4, log: 9 }
  }
}

function loadDb() {
  try {
    const raw = localStorage.getItem(DB_KEY)
    if (raw) {
      const db = JSON.parse(raw)
      if (db && Array.isArray(db.contacts) && Array.isArray(db.records)) {
        // 老版本的库里没有头像字段，按账号补一次，不重置已有数据
        if (Array.isArray(db.users)) {
          let dirty = false
          db.users.forEach((u) => {
            if (u.avatar === undefined) {
              u.avatar = u.id === 1 ? 'g1' : u.id === 2 ? 'g3' : u.id === 3 ? 'g6' : ''
              dirty = true
            }
          })
          if (dirty) localStorage.setItem(DB_KEY, JSON.stringify(db))
        }
        // 老库的记录没有作废字段，统一补成正常，否则会被“只查正常记录”过滤掉
        if (Array.isArray(db.records) && db.records.some((r) => r.status === undefined)) {
          db.records.forEach((r) => {
            if (r.status === undefined) r.status = 1
          })
          localStorage.setItem(DB_KEY, JSON.stringify(db))
        }
        // 老库没有记录类型，统一补成人情往来，否则加类型筛选后人情的账会消失
        if (Array.isArray(db.records) && db.records.some((r) => r.recordKind === undefined)) {
          db.records.forEach((r) => {
            if (r.recordKind === undefined) r.recordKind = 'gift'
          })
          localStorage.setItem(DB_KEY, JSON.stringify(db))
        }
        // 老库的对象没有停用字段，统一补成启用
        if (Array.isArray(db.contacts) && db.contacts.some((c) => c.status === undefined)) {
          db.contacts.forEach((c) => {
            if (c.status === undefined) c.status = 1
          })
          localStorage.setItem(DB_KEY, JSON.stringify(db))
        }
        // 老库里的只读演示账号是停用状态，一次性放开，让「只读视角」能直接点进去看（之后手动停用不会被反复改回）
        if (!db.flags) db.flags = {}
        if (!db.flags.viewerDemoUnlocked && Array.isArray(db.users)) {
          const v = db.users.find((u) => u.role === 'viewer')
          if (v && v.status === 0) v.status = 1
          db.flags.viewerDemoUnlocked = true
          localStorage.setItem(DB_KEY, JSON.stringify(db))
        }
        // 老库没有操作日志：建空列表并留一条说明，进页面不会以为功能没做
        if (!Array.isArray(db.logs) || db.logs.length === 0) {
          db.logs = [
            {
              id: 1,
              userId: null,
              username: null,
              realName: '系统',
              action: 'SYSTEM_NOTE',
              targetType: '',
              targetId: null,
              detail: '操作日志从这一版开始记录，更早的操作没有留下痕迹；日志只增不删，仅管理员可查',
              ip: '-',
              result: 1,
              createdAt: nowText()
            }
          ]
          if (!db.seq) db.seq = {}
          db.seq.log = 2
          localStorage.setItem(DB_KEY, JSON.stringify(db))
        }
        if (db.seq && !db.seq.log) {
          db.seq.log = 1
          localStorage.setItem(DB_KEY, JSON.stringify(db))
        }
        return db
      }
    }
  } catch (e) {
    // 解析失败则重置为初始数据
  }
  const db = seedDb()
  localStorage.setItem(DB_KEY, JSON.stringify(db))
  return db
}

function saveDb(db) {
  localStorage.setItem(DB_KEY, JSON.stringify(db))
}

function currentUser() {
  try {
    const u = JSON.parse(localStorage.getItem('user') || '{}')
    if (u && u.role) return u
  } catch (e) {
    // 忽略
  }
  return null
}

function contactOf(db, id) {
  return db.contacts.find((x) => x.id === Number(id))
}

function contactName(db, id) {
  const c = contactOf(db, id)
  return c ? c.name : ''
}

function contactAddress(db, id) {
  const c = contactOf(db, id)
  return c ? c.address || '' : ''
}

function refreshContactName(db) {
  db.records.forEach((r) => {
    r.contactName = contactName(db, r.contactId)
    r.contactAddress = contactAddress(db, r.contactId)
  })
}

/* 姓名 + 地址是对象唯一标识：同名必须带地址，同名同地址视为重复 */
function sameName(db, name, exceptId) {
  const n = String(name || '').trim()
  return db.contacts.some((c) => c.name === n && Number(c.id) !== Number(exceptId))
}

function checkContact(db, body, exceptId) {
  const name = String(body.name || '').trim()
  const address = String(body.address || '').trim()
  if (!name) return { error: '请填写姓名' }
  if (!address && sameName(db, name, exceptId)) {
    return { error: '已有同名对象，请填写地址以便区分' }
  }
  const dup = db.contacts.some(
    (c) => c.name === name && String(c.address || '').trim() === address && Number(c.id) !== Number(exceptId)
  )
  if (dup) return { error: '姓名和地址都相同，已有这条对象' }
  return { name, address }
}

/* ---------------- zip / xlsx 打包（无第三方依赖） ---------------- */

const CRC_TABLE = (() => {
  const t = new Uint32Array(256)
  for (let n = 0; n < 256; n++) {
    let c = n
    for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1
    t[n] = c >>> 0
  }
  return t
})()

function crc32(bytes) {
  let c = 0xffffffff
  for (let i = 0; i < bytes.length; i++) c = CRC_TABLE[(c ^ bytes[i]) & 0xff] ^ (c >>> 8)
  return (c ^ 0xffffffff) >>> 0
}

const textEncoder = new TextEncoder()

function toBytes(data) {
  return typeof data === 'string' ? textEncoder.encode(data) : data
}

/** 以 store（不压缩）方式打包为 zip Blob，Windows 资源管理器与常见解压工具均可打开 */
/* xlsx 本身就是 zip 容器：MIME 必须写 Excel 的，否则浏览器会按“压缩包”存盘/显示 */
const MIME_XLSX = 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'

function buildZip(files, mime = 'application/zip') {
  const parts = []
  const central = []
  let offset = 0
  files.forEach((f) => {
    const nameBytes = textEncoder.encode(f.name)
    const data = toBytes(f.data)
    const crc = crc32(data)
    const local = new DataView(new ArrayBuffer(30))
    local.setUint32(0, 0x04034b50, true)
    local.setUint16(4, 20, true)
    local.setUint16(6, 0x0800, true)
    local.setUint16(8, 0, true)
    local.setUint16(10, 0, true)
    local.setUint16(12, 0x0021, true)
    local.setUint32(14, crc, true)
    local.setUint32(18, data.length, true)
    local.setUint32(22, data.length, true)
    local.setUint16(26, nameBytes.length, true)
    parts.push(new Uint8Array(local.buffer), nameBytes, data)

    const cd = new DataView(new ArrayBuffer(46))
    cd.setUint32(0, 0x02014b50, true)
    cd.setUint16(4, 20, true)
    cd.setUint16(6, 20, true)
    cd.setUint16(8, 0x0800, true)
    cd.setUint16(10, 0, true)
    cd.setUint16(12, 0, true)
    cd.setUint16(14, 0x0021, true)
    cd.setUint32(16, crc, true)
    cd.setUint32(20, data.length, true)
    cd.setUint32(24, data.length, true)
    cd.setUint16(28, nameBytes.length, true)
    cd.setUint32(42, offset, true)
    central.push(new Uint8Array(cd.buffer), nameBytes)

    offset += 30 + nameBytes.length + data.length
  })
  const centralSize = central.reduce((sum, x) => sum + x.length, 0)
  const end = new DataView(new ArrayBuffer(22))
  end.setUint32(0, 0x06054b50, true)
  end.setUint16(8, files.length, true)
  end.setUint16(10, files.length, true)
  end.setUint32(12, centralSize, true)
  end.setUint32(16, offset, true)
  return new Blob([...parts, ...central, new Uint8Array(end.buffer)], { type: mime })
}

function xmlEscape(v) {
  return String(v == null ? '' : v)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
}

function colName(i) {
  let s = ''
  let n = i
  while (n >= 0) {
    s = String.fromCharCode(65 + (n % 26)) + s
    n = Math.floor(n / 26) - 1
  }
  return s
}

/** 生成最小可用 xlsx（inlineStr 单元格），Excel / WPS 可直接打开 */
function buildXlsx(header, rows) {
  const cell = (ref, value) => {
    if (value == null || value === '') return ''
    if (typeof value === 'number' && Number.isFinite(value)) {
      return `<c r="${ref}"><v>${value}</v></c>`
    }
    return `<c r="${ref}" t="inlineStr"><is><t>${xmlEscape(value)}</t></is></c>`
  }
  const headRow = `<row r="1">${header.map((h, i) => cell(`${colName(i)}1`, h)).join('')}</row>`
  const bodyRows = rows
    .map((r, ri) => {
      const n = ri + 2
      return `<row r="${n}">${r.map((v, ci) => cell(`${colName(ci)}${n}`, v)).join('')}</row>`
    })
    .join('')
  // 列宽先给好，别让人一打开就是一堆挤在一起的窄列
  const cols =
    '<cols>' +
    '<col min="1" max="1" width="12" customWidth="1"/>' +
    '<col min="2" max="2" width="12" customWidth="1"/>' +
    '<col min="3" max="3" width="24" customWidth="1"/>' +
    '<col min="4" max="8" width="10" customWidth="1"/>' +
    '<col min="9" max="9" width="12" customWidth="1"/>' +
    '<col min="10" max="10" width="20" customWidth="1"/>' +
    '<col min="11" max="11" width="24" customWidth="1"/>' +
    '</cols>'
  const sheet =
    '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>' +
    '<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">' +
    cols +
    '<sheetData>' +
    headRow +
    bodyRows +
    '</sheetData></worksheet>'
  const files = [
    {
      name: '[Content_Types].xml',
      data:
        '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>' +
        '<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">' +
        '<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>' +
        '<Default Extension="xml" ContentType="application/xml"/>' +
        '<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>' +
        '<Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>' +
        '</Types>'
    },
    {
      name: '_rels/.rels',
      data:
        '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>' +
        '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">' +
        '<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>' +
        '</Relationships>'
    },
    {
      name: 'xl/workbook.xml',
      data:
        '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>' +
        '<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">' +
        '<sheets><sheet name="人情记录" sheetId="1" r:id="rId1"/></sheets></workbook>'
    },
    {
      name: 'xl/_rels/workbook.xml.rels',
      data:
        '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>' +
        '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">' +
        '<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>' +
        '</Relationships>'
    },
    { name: 'xl/worksheets/sheet1.xml', data: sheet }
  ]
  return buildZip(files, MIME_XLSX)
}

function sqlEscape(v) {
  if (v == null) return 'NULL'
  return `'${String(v).replace(/\\/g, '\\\\').replace(/'/g, "''")}'`
}

function buildBackupSql(db) {
  const lines = []
  lines.push('-- 人情账本演示实例数据导出')
  lines.push(`-- 导出时间：${new Date().toISOString()}`)
  lines.push('-- 说明：本文件由前端演示模式生成，结构与生产环境 mysqldump 导出一致（含建表与数据）。')
  lines.push('')
  lines.push('SET NAMES utf8mb4;')
  lines.push('CREATE TABLE IF NOT EXISTS contact (')
  lines.push('  id BIGINT PRIMARY KEY AUTO_INCREMENT,')
  lines.push('  name VARCHAR(50) NOT NULL,')
  lines.push('  address VARCHAR(200) NOT NULL DEFAULT \'\',')
  lines.push('  remark VARCHAR(500),')
  lines.push('  created_at DATETIME, updated_at DATETIME,')
  lines.push('  UNIQUE KEY uk_contact_name_address (name,address)')
  lines.push(') ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;')
  lines.push('')
  db.contacts.forEach((c) => {
    lines.push(
      `INSERT INTO contact (id,name,address,remark) VALUES (${c.id},${sqlEscape(c.name)},${sqlEscape(c.address || '')},${sqlEscape(c.remark)});`
    )
  })
  lines.push('')
  lines.push('CREATE TABLE IF NOT EXISTS gift_record (')
  lines.push('  id BIGINT PRIMARY KEY AUTO_INCREMENT,')
  lines.push('  contact_id BIGINT NOT NULL,')
  lines.push("  record_kind VARCHAR(10) NOT NULL DEFAULT 'gift', debt_sub_type VARCHAR(10),")
  lines.push('  record_date DATE NOT NULL,')
  lines.push('  reason VARCHAR(50), gift_category VARCHAR(30),')
  lines.push('  amount DECIMAL(12,2), gift_content VARCHAR(200),')
  lines.push('  direction VARCHAR(10), remark VARCHAR(500),')
  lines.push('  creator_id BIGINT, version INT DEFAULT 0,')
  lines.push('  status TINYINT NOT NULL DEFAULT 1,')
  lines.push('  created_at DATETIME, updated_at DATETIME')
  lines.push(') ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;')
  lines.push('')
  db.records.forEach((r) => {
    lines.push(
      `INSERT INTO gift_record (id,contact_id,record_kind,debt_sub_type,record_date,reason,gift_category,amount,gift_content,direction,remark) VALUES (${r.id},${r.contactId},${sqlEscape(r.recordKind || 'gift')},${sqlEscape(r.debtSubType)},${sqlEscape(r.recordDate)},${sqlEscape(r.reason)},${sqlEscape(r.giftCategory)},${r.amount == null ? 'NULL' : Number(r.amount).toFixed(2)},${sqlEscape(r.giftContent)},${sqlEscape(r.direction)},${sqlEscape(r.remark)});`
    )
  })
  return lines.join('\n')
}

/* ---------------- 业务处理 ---------------- */

function round2(n) {
  return Math.round(Number(n) * 100) / 100
}

/* ---------------- 借还 ---------------- */

/**
 * 借还汇总：不算利息、不做逐笔配对，只按对象把四类流水轧出余额。
 * 余额实时算，不存冗余字段，编辑或作废后自动跟着变。
 */
function debtSummary(db) {
  const rows = debtRecords(db)
  const map = new Map()
  let receivable = 0
  let payable = 0
  let lendSum = 0
  let collectSum = 0
  let borrowSum = 0
  let repaySum = 0

  rows.forEach((r) => {
    const amount = Number(r.amount || 0)
    if (r.debtSubType === 'lend') lendSum = round2(lendSum + amount)
    else if (r.debtSubType === 'collect') collectSum = round2(collectSum + amount)
    else if (r.debtSubType === 'borrow') borrowSum = round2(borrowSum + amount)
    else if (r.debtSubType === 'repay') repaySum = round2(repaySum + amount)

    const key = Number(r.contactId)
    if (!key) return
    if (!map.has(key)) {
      map.set(key, {
        contactId: key,
        contactName: contactName(db, key),
        contactAddress: contactAddress(db, key),
        receivable: 0,
        payable: 0,
        net: 0,
        count: 0,
        lastDate: ''
      })
    }
    const item = map.get(key)
    item.count += 1
    if (!item.lastDate || r.recordDate > item.lastDate) item.lastDate = r.recordDate
    if (r.debtSubType === 'lend') item.receivable = round2(item.receivable + amount)
    else if (r.debtSubType === 'collect') item.receivable = round2(item.receivable - amount)
    else if (r.debtSubType === 'borrow') item.payable = round2(item.payable + amount)
    else if (r.debtSubType === 'repay') item.payable = round2(item.payable - amount)
  })

  const contacts = Array.from(map.values())
  let debtorCount = 0
  let creditorCount = 0
  contacts.forEach((c) => {
    c.net = round2(c.receivable - c.payable)
    receivable = round2(receivable + c.receivable)
    payable = round2(payable + c.payable)
    if (c.net > 0) debtorCount += 1
    else if (c.net < 0) creditorCount += 1
  })
  // 欠得多的排前面，结清的沉底
  contacts.sort((a, b) => Math.abs(b.net) - Math.abs(a.net))

  return {
    receivable,
    payable,
    net: round2(receivable - payable),
    debtorCount,
    creditorCount,
    lendSum,
    collectSum,
    borrowSum,
    repaySum,
    contacts
  }
}

/* 人情统计只看人情往来：借还的钱不是人情收支，混进来会让“收了多少/送了多少”虚高 */
function activeRecords(db) {
  return db.records.filter((r) => r.status !== 0 && (r.recordKind || 'gift') === 'gift')
}

function debtRecords(db) {
  return db.records.filter((r) => r.status !== 0 && r.recordKind === 'debt')
}

function debtLabel(sub) {
  if (sub === 'lend') return '借出'
  if (sub === 'collect') return '收回'
  if (sub === 'borrow') return '借入'
  if (sub === 'repay') return '偿还'
  return '借还'
}

function pageResult(db, params) {
  // 记录不删除只作废：默认只看正常的，需要时显式带上
  const withVoided = params.includeVoided === true || params.includeVoided === 'true'
  let rows = withVoided ? db.records.slice() : db.records.filter((r) => r.status !== 0)
  const keyword = (params.keyword || '').trim()
  if (keyword) {
    rows = rows.filter(
      (r) =>
        (r.reason || '').includes(keyword) ||
        (r.giftContent || '').includes(keyword) ||
        (r.remark || '').includes(keyword) ||
        contactName(db, r.contactId).includes(keyword) ||
        contactAddress(db, r.contactId).includes(keyword)
    )
  }
  if (params.recordKind) rows = rows.filter((r) => (r.recordKind || 'gift') === params.recordKind)
  if (params.debtSubType) rows = rows.filter((r) => r.debtSubType === params.debtSubType)
  if (params.direction) rows = rows.filter((r) => r.direction === params.direction)
  if (params.contactId) rows = rows.filter((r) => Number(r.contactId) === Number(params.contactId))
  if (params.startDate) rows = rows.filter((r) => r.recordDate >= params.startDate)
  if (params.endDate) rows = rows.filter((r) => r.recordDate <= params.endDate)
  rows.sort((a, b) => (a.recordDate === b.recordDate ? b.id - a.id : a.recordDate < b.recordDate ? 1 : -1))
  const pageNum = Number(params.pageNum || 1)
  const pageSize = Number(params.pageSize || 20)
  const total = rows.length
  const start = (pageNum - 1) * pageSize
  const records = rows.slice(start, start + pageSize).map((r) => ({
    ...r,
    contactName: contactName(db, r.contactId),
    contactAddress: contactAddress(db, r.contactId)
  }))
  return { records, total, pageNum, pageSize }
}

/**
 * 条目区间统计：和纸质账本核对时，纸上写着“第 12 到第 25 条”，
 * 所以按发生日期正序编号（同日按 id 正序），作废的不进编号。
 */
function rangeCheck(db, params) {
  const keyword = (params.keyword || '').trim()
  let rows = db.records.filter((r) => r.status !== 0)
  if (keyword) {
    rows = rows.filter(
      (r) =>
        (r.reason || '').includes(keyword) ||
        (r.giftContent || '').includes(keyword) ||
        (r.remark || '').includes(keyword) ||
        contactName(db, r.contactId).includes(keyword) ||
        contactAddress(db, r.contactId).includes(keyword)
    )
  }
  if (params.recordKind) rows = rows.filter((r) => (r.recordKind || 'gift') === params.recordKind)
  if (params.debtSubType) rows = rows.filter((r) => r.debtSubType === params.debtSubType)
  if (params.direction) rows = rows.filter((r) => r.direction === params.direction)
  if (params.contactId) rows = rows.filter((r) => Number(r.contactId) === Number(params.contactId))
  if (params.startDate) rows = rows.filter((r) => r.recordDate >= params.startDate)
  if (params.endDate) rows = rows.filter((r) => r.recordDate <= params.endDate)
  rows.sort((a, b) => (a.recordDate === b.recordDate ? a.id - b.id : a.recordDate < b.recordDate ? -1 : 1))

  const totalNo = rows.length
  if (!totalNo) {
    return { totalNo: 0, startNo: 1, endNo: 0, count: 0, inCount: 0, inSum: 0, outCount: 0, outSum: 0, unknownCount: 0, records: [] }
  }
  const rawFrom = Number(params.startNo || 1)
  // 序号超过总数时退回最后一条，和正式接口一致
  const from = Math.min(totalNo, Math.max(1, isNaN(rawFrom) ? 1 : rawFrom))
  const rawTo = params.endNo === undefined || params.endNo === '' ? from + 19 : Number(params.endNo)
  let to = Math.min(totalNo, isNaN(rawTo) ? totalNo : rawTo)
  if (to < from) to = from

  const slice = rows.slice(from - 1, to)
  let inCount = 0
  let outCount = 0
  let unknown = 0
  let inSum = 0
  let outSum = 0
  const records = slice.map((r) => {
    const amount = r.amount == null ? null : Number(r.amount)
    if (amount == null) unknown += 1
    if (r.direction === '收到') {
      inCount += 1
      inSum = round2(inSum + (amount || 0))
    } else if (r.direction === '送出') {
      outCount += 1
      outSum = round2(outSum + (amount || 0))
    }
    return {
      ...r,
      contactName: contactName(db, r.contactId),
      contactAddress: contactAddress(db, r.contactId)
    }
  })
  return {
    totalNo,
    startNo: from,
    endNo: to,
    count: records.length,
    inCount,
    inSum,
    outCount,
    outSum,
    unknownCount: unknown,
    records
  }
}

function overview(db) {
  let totalIn = 0
  let totalOut = 0
  let unknown = 0
  const rows = activeRecords(db)
  rows.forEach((r) => {
    if (r.amount == null) unknown += 1
    if (r.direction === '收到') totalIn += Number(r.amount || 0)
    else totalOut += Number(r.amount || 0)
  })
  return {
    totalCount: rows.length,
    totalIn: round2(totalIn),
    totalOut: round2(totalOut),
    unknownAmountCount: unknown
  }
}

function byContact(db, params) {
  const ids = String(params.ids || '')
    .split(',')
    .map((v) => Number(v.trim()))
    .filter((v) => v > 0)
  const map = new Map()
  activeRecords(db).forEach((r) => {
    const key = Number(r.contactId)
    if (ids.length && !ids.includes(key)) return
    if (!map.has(key)) {
      map.set(key, {
        contactId: key,
        contactName: contactName(db, key),
        contactAddress: contactAddress(db, key),
        count: 0,
        totalIn: 0,
        totalOut: 0
      })
    }
    const item = map.get(key)
    item.count += 1
    if (r.direction === '收到') item.totalIn = round2(item.totalIn + Number(r.amount || 0))
    else item.totalOut = round2(item.totalOut + Number(r.amount || 0))
  })
  const all = Array.from(map.values())
  // 指定对象（如对象列表当前页）时全量返回
  if (ids.length) return all
  const limit = Math.min(Number(params.limit || 20), 50)
  all.sort((a, b) => b.totalIn + b.totalOut - (a.totalIn + a.totalOut))
  if (all.length <= limit) return all
  // 对象上千时只留往来最大的若干个，其余折叠成一行
  const top = all.slice(0, limit)
  const rest = all.slice(limit)
  const folded = rest.reduce(
    (acc, item) => {
      acc.count += item.count
      acc.totalIn = round2(acc.totalIn + item.totalIn)
      acc.totalOut = round2(acc.totalOut + item.totalOut)
      return acc
    },
    { contactId: 0, contactName: `其他对象（${rest.length} 位）`, contactAddress: '', count: 0, totalIn: 0, totalOut: 0 }
  )
  top.push(folded)
  return top
}

function groupBy(db, field, params, emptyLabel) {
  const map = new Map()
  activeRecords(db).forEach((r) => {
    const raw = String(r[field] || '').trim()
    const name = raw || emptyLabel
    if (!map.has(name)) map.set(name, { name, count: 0, totalIn: 0, totalOut: 0 })
    const item = map.get(name)
    item.count += 1
    if (r.direction === '收到') item.totalIn = round2(item.totalIn + Number(r.amount || 0))
    else item.totalOut = round2(item.totalOut + Number(r.amount || 0))
  })
  const all = Array.from(map.values()).sort(
    (a, b) => b.totalIn + b.totalOut - (a.totalIn + a.totalOut)
  )
  const limit = Math.min(Number(params.limit || 12), 30)
  if (all.length <= limit) return all
  const top = all.slice(0, limit)
  const rest = all.slice(limit)
  const folded = rest.reduce(
    (acc, item) => {
      acc.count += item.count
      acc.totalIn = round2(acc.totalIn + item.totalIn)
      acc.totalOut = round2(acc.totalOut + item.totalOut)
      return acc
    },
    { name: `其他（${rest.length} 项）`, count: 0, totalIn: 0, totalOut: 0 }
  )
  top.push(folded)
  return top
}

function byYear(db) {
  const map = new Map()
  activeRecords(db).forEach((r) => {
    const year = String(r.recordDate || '').slice(0, 4)
    if (!year) return
    if (!map.has(year)) map.set(year, { year, count: 0, totalIn: 0, totalOut: 0 })
    const item = map.get(year)
    item.count += 1
    if (r.direction === '收到') item.totalIn = round2(item.totalIn + Number(r.amount || 0))
    else item.totalOut = round2(item.totalOut + Number(r.amount || 0))
  })
  return Array.from(map.values()).sort((a, b) => (a.year < b.year ? -1 : 1))
}

function byMonth(db) {
  const map = new Map()
  activeRecords(db).forEach((r) => {
    const key = String(r.recordDate || '').slice(0, 7)
    if (!map.has(key)) map.set(key, { month: key, count: 0, totalIn: 0, totalOut: 0 })
    const item = map.get(key)
    item.count += 1
    if (r.direction === '收到') item.totalIn = round2(item.totalIn + Number(r.amount || 0))
    else item.totalOut = round2(item.totalOut + Number(r.amount || 0))
  })
  return Array.from(map.values()).sort((a, b) => (a.month < b.month ? -1 : 1))
}

/* ---------------- 操作日志 ---------------- */

// 演示版日志存在浏览器 localStorage 里，容量有限，只保留最近 2000 条；
// 正式环境日志落在 MySQL 的 op_log 表，全量保留、只增不删
const LOG_LIMIT = 2000

function nowText() {
  const d = new Date()
  const pad = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`
}

/**
 * 记一条操作日志。内部不写盘，调用方在 saveDb 之前调用即可一次落盘。
 * extra 可带 result / targetType / targetId / userId / username / realName
 */
function addLog(db, action, detail, extra = {}) {
  if (!Array.isArray(db.logs)) db.logs = []
  if (!db.seq.log) db.seq.log = 1
  const me = currentUser()
  const actorId = extra.userId !== undefined ? extra.userId : me ? me.userId : null
  const u = actorId ? (db.users || []).find((x) => x.id === actorId) : null
  db.logs.unshift({
    id: db.seq.log++,
    userId: actorId || null,
    username: extra.username || (u ? u.username : null),
    realName: extra.realName || (u ? u.realName : null),
    action,
    targetType: extra.targetType || '',
    targetId: extra.targetId == null ? null : extra.targetId,
    detail,
    ip: '本机浏览器',
    result: extra.result == null ? 1 : extra.result,
    createdAt: nowText()
  })
  if (db.logs.length > LOG_LIMIT) db.logs.length = LOG_LIMIT
}

/* 日志详情统一写得像人话：对象（地址）方向·事由 ¥金额（日期） */
function describeRecord(db, r) {
  const name = contactName(db, r.contactId) || '未知对象'
  const addr = contactAddress(db, r.contactId)
  let text = addr ? `${name}（${addr}）` : name
  if (r.recordKind === 'debt') text += ' ' + debtLabel(r.debtSubType)
  if (r.direction) text += ' ' + r.direction
  if (r.reason) text += '·' + r.reason
  if (r.amount != null && r.amount !== '') text += ' ¥' + Number(r.amount)
  else if (r.giftContent) text += ' ' + r.giftContent
  if (r.recordDate) text += `（${r.recordDate}）`
  return text
}

function roleText(role) {
  if (role === 'admin') return '管理员'
  if (role === 'viewer') return '只读'
  return '录入'
}

function describeContact(c) {
  if (!c) return '对象未知'
  return c.address ? `${c.name}（${c.address}）` : c.name
}

const ok = (data) => ({ code: 200, message: 'success', data })
const fail = (code, message) => ({ code, message, data: null })

function handle(config) {
  const method = (config.method || 'get').toLowerCase()
  let url = String(config.url || '')
  if (url.startsWith('/api')) url = url.slice(4)
  if (!url.startsWith('/')) url = '/' + url
  const params = config.params || {}
  let body = {}
  if (config.data != null) {
    if (typeof config.data === 'string') {
      try {
        body = JSON.parse(config.data)
      } catch (e) {
        body = {}
      }
    } else {
      body = config.data
    }
  }
  const db = loadDb()
  refreshContactName(db)
  const user = currentUser()
  const isViewer = user && user.role === 'viewer'
  const isAdmin = user && user.role === 'admin'

  // 登录
  if (url === '/auth/login' && method === 'post') {
    if (/[^\x21-\x7e]/.test(body.password || '')) {
      addLog(db, 'AUTH_LOGIN_FAIL', '登录失败：密码含非法字符', { result: 0, targetType: 'AUTH', username: body.username || '' })
      saveDb(db)
      return fail(400, '密码只能用英文字母、数字和英文符号，不能有中文、空格、全角字符或表情')
    }
    const u = db.users.find((x) => x.username === body.username)
    if (!u || u.password !== body.password) {
      addLog(db, 'AUTH_LOGIN_FAIL', '登录失败：账号或密码错误', { result: 0, targetType: 'AUTH', username: body.username || '' })
      saveDb(db)
      return fail(401, '账号或密码错误')
    }
    if (u.status === 0) {
      addLog(db, 'AUTH_LOGIN_FAIL', '登录失败：账号已停用', { result: 0, targetType: 'AUTH', userId: u.id, username: u.username })
      saveDb(db)
      return fail(403, '账号已停用，请联系管理员')
    }
    addLog(db, 'AUTH_LOGIN', '登录成功', { targetType: 'AUTH', targetId: u.id, userId: u.id, username: u.username })
    saveDb(db)
    return ok({
      token: `demo-token-${u.id}`,
      userId: u.id,
      username: u.username,
      realName: u.realName,
      role: u.role,
      avatar: u.avatar || '',
      /* 演示实例的示例账号固定，不做首登改密，否则每次清缓存都进不去 */
      mustChangePwd: false
    })
  }
  if (url === '/auth/me' && method === 'get') {
    if (!user) return fail(401, '未登录或登录已过期')
    const me = db.users.find((x) => x.id === user.userId)
    if (!me) return fail(401, '账号不存在')
    if (me.status === 0) return fail(403, '账号已停用，请联系管理员')
    return ok({ userId: me.id, username: me.username, realName: me.realName, role: me.role, avatar: me.avatar || '', mustChangePwd: false })
  }
  // 保活：演示实例没有服务端会话，直接应答，不弹多余提示
  if (url === '/auth/keepalive' && method === 'get') {
    if (!user) return fail(401, '未登录或登录已过期')
    return ok(null)
  }

  // 记录
  if (url === '/records/range' && method === 'get') return ok(rangeCheck(db, params))
  if (url === '/records' && method === 'get') return ok(pageResult(db, params))
  // 借还：流水分页走记录表，余额另算一份
  if (url === '/debts' && method === 'get') return ok(pageResult(db, { ...params, recordKind: 'debt' }))
  if (url === '/debts/summary' && method === 'get') return ok(debtSummary(db))
  if (url === '/records' && method === 'post') {
    if (isViewer) return fail(403, '只读用户无权执行该操作')
    if (!body.contactId) return fail(400, '请选择往来对象')
    const target = db.contacts.find((c) => c.id === Number(body.contactId))
    if (!target) return fail(400, '往来对象不存在')
    if (target.status === 0) return fail(400, '该往来对象已停用，请换一个对象或先恢复启用')
    const id = db.seq.record++
    const kind = body.recordKind === 'debt' ? 'debt' : 'gift'
    if (kind === 'debt') {
      if (!['lend', 'collect', 'borrow', 'repay'].includes(body.debtSubType)) {
        return fail(400, '请选择借还类型')
      }
      if (body.amount == null || body.amount === '') return fail(400, '借还记录要填金额')
    } else if (!body.direction) {
      return fail(400, '请选择方向（收到/送出）')
    }
    const row = {
      id,
      contactId: Number(body.contactId),
      recordKind: kind,
      debtSubType: kind === 'debt' ? body.debtSubType : '',
      recordDate: body.recordDate,
      reason: kind === 'debt' ? '' : body.reason || '',
      giftCategory: kind === 'debt' ? '' : body.giftCategory || '',
      // 送实物常常不知道价钱，留空就是“金额不详”，不要当成 0 元
      amount: body.amount == null || body.amount === '' ? null : round2(body.amount),
      giftContent: kind === 'debt' ? '' : body.giftContent || '',
      direction: kind === 'debt' ? '' : body.direction || '收到',
      remark: body.remark || '',
      // 记录不物理删除，一律带状态；作废只改这个字段
      status: 1
    }
    db.records.unshift(row)
    addLog(db, 'RECORD_CREATE', describeRecord(db, row), { targetType: 'RECORD', targetId: id })
    saveDb(db)
    return ok({
      ...row,
      contactName: contactName(db, row.contactId),
      contactAddress: contactAddress(db, row.contactId)
    })
  }
  if (url === '/records' && method === 'put') {
    if (isViewer) return fail(403, '只读用户无权执行该操作')
    const idx = db.records.findIndex((x) => x.id === Number(body.id))
    if (idx < 0) return fail(404, '记录不存在')
    if (db.records[idx].status === 0) return fail(400, '这条记录已作废，恢复后才能修改')
    db.records[idx] = {
      ...db.records[idx],
      ...body,
      amount: body.amount == null || body.amount === '' ? null : round2(body.amount),
      contactId: Number(body.contactId)
    }
    addLog(db, 'RECORD_UPDATE', describeRecord(db, db.records[idx]), { targetType: 'RECORD', targetId: db.records[idx].id })
    saveDb(db)
    return ok(db.records[idx])
  }
  // 记录不删除只作废：DELETE 下线，改成切状态；日志里引用的那一笔不能凭空消失
  if (/^\/records\/\d+\/status$/.test(url) && method === 'put') {
    if (isViewer) return fail(403, '只读用户无权执行该操作')
    const id = Number(url.split('/')[2])
    const status = Number(params.status)
    if (status !== 0 && status !== 1) return fail(400, '状态值不合法')
    const row = db.records.find((x) => x.id === id)
    if (!row) return fail(404, '记录不存在')
    if (row.status === status) return ok(null)
    row.status = status
    addLog(
      db,
      status === 0 ? 'RECORD_VOID' : 'RECORD_RESTORE',
      (status === 0 ? '作废往来：' : '恢复往来：') + describeRecord(db, row),
      { targetType: 'RECORD', targetId: id }
    )
    saveDb(db)
    return ok(null)
  }
  if (url === '/records/export' && method === 'get') {
    // 作废的账不进导出文件
    const all = pageResult(db, { ...params, pageNum: 1, pageSize: 100000, includeVoided: false })
    const header = ['日期', '往来对象', '对象地址', '记录类型', '借还类型', '方向', '事由', '类型', '金额', '明细', '备注']
    const rows = all.records.map((r) => [
      r.recordDate,
      r.contactName || contactName(db, r.contactId),
      r.contactAddress || contactAddress(db, r.contactId),
      r.recordKind === 'debt' ? '借还' : '人情',
      r.recordKind === 'debt' ? debtLabel(r.debtSubType) : '',
      r.direction || '',
      r.reason || '',
      r.giftCategory || '',
      r.amount == null ? '' : Number(r.amount),
      r.giftContent || '',
      r.remark || ''
    ])
    const kindText = params.recordKind === 'debt' ? '借还' : params.recordKind === 'gift' ? '人情' : '往来'
    addLog(db, 'RECORD_EXPORT', `导出${kindText}记录 ${rows.length} 条`, { targetType: 'RECORD' })
    saveDb(db)
    return { blob: buildXlsx(header, rows) }
  }

  // 往来对象
  if (url === '/contacts' && method === 'get') {
    const keyword = (params.keyword || '').trim()
    const includeDisabled = String(params.includeDisabled || '') === 'true'
    const list = db.contacts
      .filter((c) => includeDisabled || c.status !== 0)
      .filter(
        (c) => !keyword || c.name.includes(keyword) || String(c.address || '').includes(keyword)
      )
      .sort((a, b) => (a.name === b.name ? a.id - b.id : a.name < b.name ? -1 : 1))
      .map((c) => ({ ...c }))
    const pageNum = Number(params.pageNum || 1)
    const pageSize = Number(params.pageSize || 20)
    const start = (pageNum - 1) * pageSize
    return ok({
      records: list.slice(start, start + pageSize),
      total: list.length,
      pageNum,
      pageSize
    })
  }
  if (url === '/contacts/options' && method === 'get') {
    const keyword = (params.keyword || '').trim()
    const limit = Math.min(Number(params.limit || 20), 50)
    const list = db.contacts
      .filter((c) => c.status !== 0)
      .filter(
        (c) => !keyword || c.name.includes(keyword) || String(c.address || '').includes(keyword)
      )
      .sort((a, b) => (a.name === b.name ? a.id - b.id : a.name < b.name ? -1 : 1))
      .slice(0, limit)
      .map((c) => ({ id: c.id, name: c.name, address: c.address || '' }))
    return ok(list)
  }
  if (url === '/contacts/all' && method === 'get') {
    return ok(db.contacts.filter((c) => c.status !== 0).map((c) => ({ ...c })))
  }
  if (url === '/contacts' && method === 'post') {
    if (isViewer) return fail(403, '只读用户无权执行该操作')
    const checked = checkContact(db, body, 0)
    if (checked.error) return fail(400, checked.error)
    const row = {
      id: db.seq.contact++,
      name: checked.name,
      address: checked.address,
      remark: body.remark || '',
      status: 1
    }
    db.contacts.push(row)
    addLog(db, 'CONTACT_CREATE', describeContact(row), { targetType: 'CONTACT', targetId: row.id })
    saveDb(db)
    return ok(row)
  }
  if (url === '/contacts' && method === 'put') {
    if (isViewer) return fail(403, '只读用户无权执行该操作')
    const idx = db.contacts.findIndex((x) => x.id === Number(body.id))
    if (idx < 0) return fail(404, '往来对象不存在')
    const checked = checkContact(db, body, body.id)
    if (checked.error) return fail(400, checked.error)
    const used = db.records.some((r) => Number(r.contactId) === Number(body.id))
    db.contacts[idx] = {
      ...db.contacts[idx],
      name: checked.name,
      address: checked.address,
      remark: body.remark || ''
    }
    refreshContactName(db)
    addLog(db, 'CONTACT_UPDATE', describeContact(db.contacts[idx]), { targetType: 'CONTACT', targetId: db.contacts[idx].id })
    saveDb(db)
    return ok({ ...db.contacts[idx], used })
  }
  // 按 id 取一位对象：记录页从对象页跳进来时把对象名补进筛选框
  if (/^\/contacts\/\d+$/.test(url) && method === 'get') {
    const id = Number(url.split('/')[2])
    const c = db.contacts.find((x) => x.id === id)
    if (!c) return fail(404, '对象不存在')
    return ok({ ...c })
  }
  // 对象不删除，只停用/启用
  if (/^\/contacts\/\d+\/status$/.test(url) && method === 'put') {
    if (isViewer) return fail(403, '只读用户无权执行该操作')
    const id = Number(url.split('/')[2])
    const status = Number(params.status)
    if (status !== 0 && status !== 1) return fail(400, '状态值不合法')
    const c = db.contacts.find((x) => x.id === id)
    if (!c) return fail(404, '对象不存在')
    c.status = status
    addLog(db, status === 0 ? 'CONTACT_DISABLE' : 'CONTACT_ENABLE',
      `${status === 0 ? '停用对象：' : '启用对象：'}${describeContact(c)}`,
      { targetType: 'CONTACT', targetId: c.id })
    saveDb(db)
    return ok(null)
  }

  // 统计
  if (url === '/stats/overview') return ok(overview(db))
  if (url === '/stats/by-contact') return ok(byContact(db, params))
  if (url === '/stats/by-month') return ok(byMonth(db))
  if (url === '/stats/by-year') return ok(byYear(db))
  if (url === '/stats/by-reason') return ok(groupBy(db, 'reason', params, '未填写事由'))
  if (url === '/stats/by-category') return ok(groupBy(db, 'giftCategory', params, '未分类'))

  // 用户
  if (url === '/users' && method === 'get') {
    if (!isAdmin) return fail(403, '无权执行该操作')
    return ok(db.users.map((u) => ({ id: u.id, username: u.username, realName: u.realName, role: u.role, status: u.status })))
  }
  if (url === '/users' && method === 'post') {
    if (!isAdmin) return fail(403, '无权执行该操作')
    if (!body.username) return fail(400, '请填写账号')
    const exists = db.users.some((u) => u.username === body.username)
    if (exists) return fail(400, '账号已存在')
    const row = {
      id: db.seq.user++,
      username: body.username,
      password: body.password || '',
      realName: body.realName || '',
      role: body.role || 'normal',
      status: 1
    }
    db.users.push(row)
    addLog(db, 'USER_CREATE', `新增账号 ${row.username}（${row.realName || '-'}·${roleText(row.role)}）`, { targetType: 'USER', targetId: row.id })
    saveDb(db)
    return ok({ id: row.id, username: row.username, realName: row.realName, role: row.role, status: row.status })
  }
  if (url === '/users' && method === 'put') {
    if (!isAdmin) return fail(403, '无权执行该操作')
    const u = db.users.find((x) => x.id === Number(body.id))
    if (!u) return fail(404, '用户不存在')
    if (body.realName != null) u.realName = body.realName
    if (body.role) u.role = body.role
    if (body.password) u.password = body.password
    addLog(db, 'USER_UPDATE', `修改账号 ${u.username}（${u.realName || '-'}·${roleText(u.role)}）`, { targetType: 'USER', targetId: u.id })
    saveDb(db)
    return ok({ id: u.id, username: u.username, realName: u.realName, role: u.role })
  }
  // 自己改个人信息：姓名与头像，只影响自己
  if (url === '/users/me/profile' && method === 'put') {
    if (!user || !user.userId) return fail(401, '未登录或登录已过期')
    const u = db.users.find((x) => x.id === user.userId)
    if (!u) return fail(404, '用户不存在')
    if (!body.realName) return fail(400, '姓名不能为空')
    u.realName = String(body.realName).trim()
    u.avatar = body.avatar || null
    const avatarLabel = !u.avatar ? '头像清空' : String(u.avatar).startsWith('data:image/') ? '头像换成本人照片' : `头像换成预置配色 ${u.avatar}`
    addLog(db, 'PROFILE_UPDATE', `修改个人信息：${u.realName}，${avatarLabel}`, { targetType: 'USER', targetId: u.id })
    saveDb(db)
    // 演示模式下当前登录人就是自己，顺手把本地登录态也更新掉
    const cur = JSON.parse(localStorage.getItem('user') || '{}')
    localStorage.setItem('user', JSON.stringify({ ...cur, realName: u.realName, avatar: u.avatar || '' }))
    return ok({ id: u.id, username: u.username, realName: u.realName, role: u.role, status: u.status, avatar: u.avatar || '' })
  }

  // 自己改密码：必须验原密码
  if (url === '/users/me/password' && method === 'put') {
    if (!user || !user.userId) return fail(401, '未登录或登录已过期')
    const u = db.users.find((x) => x.id === user.userId)
    if (!u) return fail(404, '用户不存在')
    if (u.password !== body.oldPassword) return fail(400, '原密码不对')
    if (!body.newPassword || body.newPassword.length < 12) return fail(400, '新密码至少 12 位')
    if (body.newPassword === body.oldPassword) return fail(400, '新密码不能和原密码一样')
    u.password = body.newPassword
    addLog(db, 'PASSWORD_CHANGE', `修改本人密码：${u.username}`, { targetType: 'USER', targetId: u.id })
    saveDb(db)
    return ok(null)
  }

  // 管理员重置密码：系统随机生成 16 位，大小写加数字
  if (/^\/users\/\d+\/reset-password$/.test(url) && method === 'post') {
    if (!isAdmin) return fail(403, '无权执行该操作')
    const id = Number(url.split('/')[2])
    if (id === user.userId) return fail(400, '改自己的密码请用「修改密码」，需要先填原密码')
    const u = db.users.find((x) => x.id === id)
    if (!u) return fail(404, '用户不存在')
    const chars = 'abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789'
    let pwd = ''
    while (true) {
      pwd = Array.from({ length: 16 }, () => chars[Math.floor(Math.random() * chars.length)]).join('')
      if (/[a-z]/.test(pwd) && /[A-Z]/.test(pwd) && /[0-9]/.test(pwd)) break
    }
    u.password = pwd
    addLog(db, 'USER_RESET_PASSWORD', `重置账号密码：${u.username}（${u.realName || '-'}）`, { targetType: 'USER', targetId: u.id })
    saveDb(db)
    return ok(pwd)
  }

  // 用户只停用不删除：PUT /users/{id}/status?status=0|1
  if (/^\/users\/\d+\/status$/.test(url) && method === 'put') {
    if (!isAdmin) return fail(403, '无权执行该操作')
    const id = Number(url.split('/')[2])
    const status = Number(params.status)
    if (status !== 0 && status !== 1) return fail(400, '状态值不合法')
    if (id === user.userId && status === 0) return fail(400, '不能停用当前登录账号')
    const u = db.users.find((x) => x.id === id)
    if (!u) return fail(404, '用户不存在')
    if (status === 0 && u.role === 'admin' && db.users.filter((x) => x.role === 'admin' && x.status === 1).length <= 1) {
      return fail(400, '至少保留一个启用状态的管理员')
    }
    u.status = status
    addLog(db, status === 0 ? 'USER_DISABLE' : 'USER_ENABLE',
      `${status === 0 ? '停用账号：' : '启用账号：'}${u.username}（${u.realName || '-'}）`,
      { targetType: 'USER', targetId: u.id })
    saveDb(db)
    return ok(null)
  }

  // 操作日志，只有管理员能看；登录类走 /logs/auth，这里跟真库一样排除掉，别混进业务标签
  if (url === '/logs' && method === 'get') {
    if (!isAdmin) return fail(403, '无权查看操作日志')
    let rows = (Array.isArray(db.logs) ? db.logs : []).filter((r) => !String(r.action || '').startsWith('AUTH_'))
    if (params.action) rows = rows.filter((r) => r.action === params.action)
    if (params.keyword) {
      const kw = String(params.keyword).trim().toLowerCase()
      rows = rows.filter((r) =>
        [r.realName, r.username, r.detail, r.ip].some((v) => String(v || '').toLowerCase().includes(kw))
      )
    }
    if (params.startDate) rows = rows.filter((r) => String(r.createdAt).slice(0, 10) >= params.startDate)
    if (params.endDate) rows = rows.filter((r) => String(r.createdAt).slice(0, 10) <= params.endDate)
    const pageNum = Math.max(Number(params.pageNum || 1), 1)
    const pageSize = Math.min(Math.max(Number(params.pageSize || 20), 1), 100)
    const start = (pageNum - 1) * pageSize
    return ok({ records: rows.slice(start, start + pageSize), total: rows.length, pageNum, pageSize })
  }

  // 登录记录：单独一张表，界面上是「登录记录」标签；演示数据仍共用一个数组，按动作前缀筛
  if (url === '/logs/auth' && method === 'get') {
    if (!isAdmin) return fail(403, '无权查看登录记录')
    let rows = (Array.isArray(db.logs) ? db.logs : []).filter((r) => String(r.action || '').startsWith('AUTH_'))
    if (params.action) rows = rows.filter((r) => r.action === params.action)
    if (params.keyword) {
      const kw = String(params.keyword).trim().toLowerCase()
      rows = rows.filter((r) =>
        [r.realName, r.username, r.detail, r.ip].some((v) => String(v || '').toLowerCase().includes(kw))
      )
    }
    if (params.startDate) rows = rows.filter((r) => String(r.createdAt).slice(0, 10) >= params.startDate)
    if (params.endDate) rows = rows.filter((r) => String(r.createdAt).slice(0, 10) <= params.endDate)
    const pageNum = Math.max(Number(params.pageNum || 1), 1)
    const pageSize = Math.min(Math.max(Number(params.pageSize || 20), 1), 100)
    const start = (pageNum - 1) * pageSize
    return ok({ records: rows.slice(start, start + pageSize), total: rows.length, pageNum, pageSize })
  }

  // 备份下载
  if (url === '/backup/download' && method === 'get') {
    if (!isAdmin) return fail(403, '无权执行该操作')
    const stamp = new Date()
    const pad = (n) => String(n).padStart(2, '0')
    const ts = `${stamp.getFullYear()}${pad(stamp.getMonth() + 1)}${pad(stamp.getDate())}_${pad(stamp.getHours())}${pad(stamp.getMinutes())}${pad(stamp.getSeconds())}`
    const manifest = [
      '人情账本 备份包（演示实例）',
      `生成时间：${stamp.toLocaleString('zh-CN')}`,
      '数据库：gift_ledger',
      '应用版本：1.0.0',
      '',
      '文件清单：',
      'db/gift_ledger.sql        数据库结构与数据导出',
      'config/nginx.conf         对外服务配置（生产环境不含 .env 与证书私钥）',
      'restore-notes.txt         恢复说明（口令、密钥、证书标识怎么填）',
      'manifest.txt              本清单文件'
    ].join('\n')
    const nginxConf = [
      '# 生产环境对外服务配置（节选）',
      'server {',
      '    listen 443 ssl;',
      '    ssl_certificate     /etc/nginx/cert/fullchain.pem;',
      '    ssl_certificate_key /etc/nginx/cert/privkey.pem;',
      '    location / { root /usr/share/nginx/html; try_files $uri $uri/ /index.html; }',
      '    location /api/ { proxy_pass http://backend:8080; }',
      '}'
    ].join('\n')
    const restoreNotes = [
      '人情账本 恢复说明（演示实例）',
      '',
      '本包不含 .env 真实配置，也不含 TLS 私钥与证书。',
      '恢复前要自己准备：MYSQL_ROOT_PASSWORD、JWT_SECRET（至少 32 位）、DOMAIN / SERVER_IP。',
      '证书不用恢复：nginx 容器启动时若 nginx/cert 下没有 pem，会自动生成一套自签证书。'
    ].join('\n')
    addLog(db, 'BACKUP_DOWNLOAD', '下载一键备份包（数据库 + 配置 + 恢复说明）', { targetType: 'BACKUP' })
    saveDb(db)
    const zip = buildZip([
      { name: 'db/gift_ledger.sql', data: buildBackupSql(db) },
      { name: 'config/nginx.conf', data: nginxConf },
      { name: 'restore-notes.txt', data: restoreNotes },
      { name: 'manifest.txt', data: manifest }
    ])
    return { blob: zip }
  }

  return fail(404, '接口不存在')
}

export function createDemoAdapter() {
  return (config) =>
    new Promise((resolve, reject) => {
      setTimeout(() => {
        let result
        try {
          result = handle(config)
        } catch (e) {
          reject(Object.assign(new Error('演示数据处理失败'), { config }))
          return
        }
        if (result.blob) {
          resolve({ data: result.blob, status: 200, statusText: 'OK', headers: {}, config })
          return
        }
        resolve({ data: result, status: 200, statusText: 'OK', headers: {}, config })
      }, 160)
    })
}
