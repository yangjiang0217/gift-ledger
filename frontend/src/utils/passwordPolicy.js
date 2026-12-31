/**
 * 口令策略前端镜像（与后端 PasswordPolicy.java 同一套规则）
 *
 * 为什么前端要重写一份：
 * 后端在违规时返回 400，axios 拦截器只会 reject(message)，data 里的位置信息到不了弹窗；
 * 前端本地算一遍，既能边输边提示，又不需要改拦截器。
 * 改规则时两边必须同步改，后端有 PasswordPolicyTest 兜底。
 */

export const MIN_LENGTH = 12
export const MAX_LENGTH = 64
/** BCrypt 只认前 72 字节，超出部分会被丢掉，所以按字节卡上限（中文一个字 3 字节） */
export const MAX_BYTES = 72
/** 连排阈值：3 连起算 */
export const SEQ_MIN = 3
/** 键盘路线最长识别到 8 位 */
export const KEYBOARD_MAX = 8
/** 整串重复的片块最长 4 位 */
export const BLOCK_MAX = 4

export const CODE = {
  LENGTH: 'LENGTH',
  BYTE_LENGTH: 'BYTE_LENGTH',
  ILLEGAL_CHAR: 'ILLEGAL_CHAR',
  CATEGORY: 'CATEGORY',
  KEYBOARD_PATH: 'KEYBOARD_PATH',
  SEQ_DIGIT: 'SEQ_DIGIT',
  SEQ_LETTER: 'SEQ_LETTER',
  SAME_CHAR_RUN: 'SAME_CHAR_RUN',
  BLOCK_REPEAT: 'BLOCK_REPEAT',
  WEAK_DICTIONARY: 'WEAK_DICTIONARY',
  DATE_LIKE: 'DATE_LIKE',
  PHONE_LIKE: 'PHONE_LIKE',
  ACCOUNT_LIKE: 'ACCOUNT_LIKE'
}

/** 只有这几类是「某一小段」的问题，可以在密码位置上标红；其余是整串问题 */
export const LOCAL_CODES = [CODE.KEYBOARD_PATH, CODE.SEQ_DIGIT, CODE.SEQ_LETTER, CODE.SAME_CHAR_RUN, CODE.ILLEGAL_CHAR]

const WEAK = new Set([
  '123456', '1234567', '12345678', '123456789', '1234567890',
  'password', 'password1', 'passw0rd', 'p@ssw0rd', 'admin', 'admin123', 'admin1234',
  'qwerty', 'qwertyuiop', 'qwe123', '123qwe', '1qaz2wsx', 'zaq12wsx', 'qazwsx',
  'abc123', 'abcd1234', 'a123456', 'iloveyou', 'letmein', 'welcome', 'monkey',
  'dragon', 'sunshine', 'princess', 'football', 'baseball', 'superman',
  'woaini', 'woaini1314', '5201314', '88888888', '11111111', '00000000',
  'giftledger', 'giftledger123', 'renshen', 'renqing', 'zhangben'
])

/** 键盘路线表：与后端 buildKeyboardPaths 一致，模块加载时算一次 */
const KEYBOARD_PATHS = buildKeyboardPaths()

function buildKeyboardPaths() {
  const paths = new Set()
  addGrid(paths, ['qwertyuiop', 'asdfghjkl', 'zxcvbnm'])
  addGrid(paths, ['1234567890'])
  addGrid(paths, ['789', '456', '123', ' 0 '])
  return paths
}

function addGrid(paths, rows) {
  const cells = new Map()
  rows.forEach((row, r) => {
    for (let c = 0; c < row.length; c++) {
      const ch = row[c]
      if (ch !== ' ' && !cells.has(ch)) cells.set(ch, [r, c])
    }
  })
  const dirs = [[-1, -1], [-1, 0], [-1, 1], [0, -1], [0, 1], [1, -1], [1, 0], [1, 1]]
  cells.forEach(([r0, c0], ch) => {
    dirs.forEach(([dr, dc]) => {
      let r = r0
      let c = c0
      let s = ch
      for (let step = 1; step < KEYBOARD_MAX; step++) {
        r += dr
        c += dc
        const next = cellAt(rows, r, c)
        if (!next) break
        s += next
        if (s.length >= SEQ_MIN) paths.add(s)
      }
    })
  })
}

function cellAt(rows, r, c) {
  if (r < 0 || r >= rows.length) return ''
  const row = rows[r]
  if (c < 0 || c >= row.length) return ''
  return row[c] === ' ' ? '' : row[c]
}

/** 只认可见英文字符 0x21–0x7E；空格、中文、全角、emoji 都算违规，相邻的合成一段 */
function illegalCharHits(pwd) {
  const hits = []
  let start = 0
  let end = 0
  for (let i = 0; i < pwd.length; i++) {
    const c = pwd.charCodeAt(i)
    const ok = c > 0x20 && c < 0x7f
    if (ok) {
      if (start > 0) {
        hits.push([start, end])
        start = 0
      }
    } else {
      if (start === 0) start = i + 1
      end = i + 1
    }
  }
  if (start > 0) hits.push([start, end])
  return hits
}

/** 找出第一个让累计 UTF-8 字节数超过 72 的字符位置（1 起），没超返回 0 */
function byteOverflowStart(pwd) {
  let bytes = 0
  for (let i = 0; i < pwd.length; i++) {
    const cp = pwd.codePointAt(i)
    const w = cp <= 0x7f ? 1 : cp <= 0x7ff ? 2 : cp <= 0xffff ? 3 : 4
    if (bytes + w > MAX_BYTES) return i + 1
    bytes += w
    if (w === 4) i++ // 代理对占两个 code unit
  }
  return 0
}

const isDigit = (c) => c >= '0' && c <= '9'
const isLetter = (c) => c >= 'a' && c <= 'z'

function categories(pwd) {
  let lower = false
  let upper = false
  let digit = false
  let symbol = false
  for (const c of pwd) {
    if (c >= 'a' && c <= 'z') lower = true
    else if (c >= 'A' && c <= 'Z') upper = true
    else if (c >= '0' && c <= '9') digit = true
    else symbol = true
  }
  return (lower ? 1 : 0) + (upper ? 1 : 0) + (digit ? 1 : 0) + (symbol ? 1 : 0)
}

function keyboardHits(lower, len) {
  const hits = []
  const maxSpan = Math.min(KEYBOARD_MAX, len)
  for (let span = SEQ_MIN; span <= maxSpan; span++) {
    for (let i = 0; i + span <= len; i++) {
      if (KEYBOARD_PATHS.has(lower.substr(i, span))) hits.push([i + 1, i + span])
    }
  }
  return hits
}

function digitRunHits(lower) {
  const hits = []
  const n = lower.length
  for (let i = 0; i + SEQ_MIN <= n; i++) {
    const c0 = lower[i]
    const c1 = lower[i + 1]
    const c2 = lower[i + 2]
    if (!isDigit(c0) || !isDigit(c1) || !isDigit(c2)) continue
    const d0 = c0.charCodeAt(0) - 48
    const d1 = c1.charCodeAt(0) - 48
    const d2 = c2.charCodeAt(0) - 48
    const step = d1 - d0
    if (step === d2 - d1 && (Math.abs(step) === 1 || Math.abs(step) === 2)) {
      hits.push([i + 1, i + SEQ_MIN])
    }
  }
  return hits
}

function letterRunHits(lower) {
  const hits = []
  const n = lower.length
  for (let i = 0; i + SEQ_MIN <= n; i++) {
    const c0 = lower[i]
    const c1 = lower[i + 1]
    const c2 = lower[i + 2]
    if (!isLetter(c0) || !isLetter(c1) || !isLetter(c2)) continue
    const step = c1.charCodeAt(0) - c0.charCodeAt(0)
    if (step === c2.charCodeAt(0) - c1.charCodeAt(0) && Math.abs(step) === 1) {
      hits.push([i + 1, i + SEQ_MIN])
    }
  }
  return hits
}

function sameCharHits(lower) {
  const hits = []
  const n = lower.length
  let i = 0
  while (i < n) {
    let j = i
    while (j + 1 < n && lower[j + 1] === lower[i]) j++
    if (j - i + 1 >= SEQ_MIN) hits.push([i + 1, j + 1])
    i = j + 1
  }
  return hits
}

function repeatedBlockLength(lower) {
  const n = lower.length
  for (let block = 1; block <= BLOCK_MAX; block++) {
    if (n <= block || n % block !== 0) continue
    const head = lower.slice(0, block)
    let repeated = true
    for (let i = block; i < n; i += block) {
      if (lower.slice(i, i + block) !== head) {
        repeated = false
        break
      }
    }
    if (repeated) return block
  }
  return 0
}

function looksLikeDate(s) {
  if (s.length !== 8 || !/^\d{8}$/.test(s)) return false
  const y = Number(s.slice(0, 4))
  const m = Number(s.slice(4, 6))
  const d = Number(s.slice(6, 8))
  if (m < 1 || m > 12 || d < 1) return false
  const dt = new Date(y, m - 1, d)
  const ok = dt.getFullYear() === y && dt.getMonth() === m - 1 && dt.getDate() === d
  return ok && y >= 1900 && y <= 2099
}

function looksLikePhone(s) {
  if (s.length !== 11 || !/^\d{11}$/.test(s)) return false
  return s[0] === '1' && s[1] >= '3' && s[1] <= '9'
}

/** 去掉尾部数字与符号的词干，用来识别 qwertyuiop12 这类加料弱口令 */
function stem(lower) {
  let end = lower.length
  while (end > 0) {
    const c = lower[end - 1]
    if (isDigit(c) || !/[a-z0-9]/.test(c)) end--
    else break
  }
  const s = lower.slice(0, end)
  return s.length >= 5 ? s : lower
}

function mergeInto(out, code, hits) {
  if (!hits.length) return
  hits.sort((a, b) => (a[0] === b[0] ? a[1] - b[1] : a[0] - b[0]))
  let [start, end] = hits[0]
  for (let i = 1; i < hits.length; i++) {
    const [s, e] = hits[i]
    if (s <= end) end = Math.max(end, e)
    else {
      out.push({ code, start, end })
      start = s
      end = e
    }
  }
  out.push({ code, start, end })
}

/**
 * 校验口令
 * @returns {Array<{code:string,start:number,end:number}>} 空数组表示通过；位置 1 起
 */
export function checkPassword(pwd, username, realName) {
  const out = []
  if (!pwd) {
    out.push({ code: CODE.LENGTH, start: 0, end: 0 })
    return out
  }
  const len = pwd.length
  if (len < MIN_LENGTH || len > MAX_LENGTH) out.push({ code: CODE.LENGTH, start: 1, end: len })
  const byteStart = byteOverflowStart(pwd)
  if (byteStart > 0) out.push({ code: CODE.BYTE_LENGTH, start: byteStart, end: len })
  // 只许英文可见字符：中文、全角、空格、emoji 都拒
  mergeInto(out, CODE.ILLEGAL_CHAR, illegalCharHits(pwd))

  const lower = pwd.toLowerCase()

  if (categories(pwd) < 3) out.push({ code: CODE.CATEGORY, start: 1, end: len })
  if (WEAK.has(lower) || WEAK.has(stem(lower))) out.push({ code: CODE.WEAK_DICTIONARY, start: 1, end: len })

  mergeInto(out, CODE.KEYBOARD_PATH, keyboardHits(lower, len))
  mergeInto(out, CODE.SEQ_DIGIT, digitRunHits(lower))
  mergeInto(out, CODE.SEQ_LETTER, letterRunHits(lower))
  mergeInto(out, CODE.SAME_CHAR_RUN, sameCharHits(lower))

  if (repeatedBlockLength(lower) > 0) out.push({ code: CODE.BLOCK_REPEAT, start: 1, end: len })
  if (looksLikeDate(lower)) out.push({ code: CODE.DATE_LIKE, start: 1, end: len })
  if (looksLikePhone(lower)) out.push({ code: CODE.PHONE_LIKE, start: 1, end: len })
  if (username && lower === String(username).toLowerCase()) {
    out.push({ code: CODE.ACCOUNT_LIKE, start: 1, end: len })
  }
  if (realName && pwd === realName) out.push({ code: CODE.ACCOUNT_LIKE, start: 1, end: len })

  return out
}

export function passesPassword(pwd, username, realName) {
  return checkPassword(pwd, username, realName).length === 0
}

/** 规则文案：只说位置，不复述密码内容 */
const TEXT = {
  [CODE.LENGTH]: () => `长度要在 ${MIN_LENGTH}–${MAX_LENGTH} 位之间`,
  [CODE.BYTE_LENGTH]: (v) => `第 ${v.start}–${v.end} 位让整个密码超过 ${MAX_BYTES} 字节（一个汉字算 3 字节），超出部分系统不算数，请缩短或改成字母数字`,
  [CODE.ILLEGAL_CHAR]: (v) => `第 ${v.start}–${v.end} 位有中文、全角符号、空格或表情，密码只能用英文字母、数字和英文符号`,
  [CODE.CATEGORY]: () => '要同时用到大写字母、小写字母、数字、符号里的至少三类',
  [CODE.KEYBOARD_PATH]: (v) => `第 ${v.start}–${v.end} 位在键盘上是横着、竖着或斜着连着的，换掉`,
  [CODE.SEQ_DIGIT]: (v) => `第 ${v.start}–${v.end} 位是连续数字（含步长 2 的等差），换掉`,
  [CODE.SEQ_LETTER]: (v) => `第 ${v.start}–${v.end} 位是连续字母（如 abc、zyx），换掉`,
  [CODE.SAME_CHAR_RUN]: (v) => `第 ${v.start}–${v.end} 位是同一个字符连着出现，换掉`,
  [CODE.BLOCK_REPEAT]: () => '整串是同一小段重复出来的，换掉',
  [CODE.WEAK_DICTIONARY]: () => '这是常见弱口令（或常见词加几位数字），换掉',
  [CODE.DATE_LIKE]: () => '整串是一个日期，换掉',
  [CODE.PHONE_LIKE]: () => '整串是一个手机号，换掉',
  [CODE.ACCOUNT_LIKE]: () => '不能和账号名或姓名一样'
}

export function describeViolation(v) {
  const f = TEXT[v.code]
  return f ? f(v) : '不符合口令要求'
}

/** 把违规区间摊到每一位上，用于逐位标红；只标「某一段」的问题，整串问题不标 */
export function badPositions(violations) {
  const set = new Set()
  violations.forEach((v) => {
    if (!LOCAL_CODES.includes(v.code)) return
    for (let i = v.start; i <= v.end; i++) set.add(i)
  })
  return set
}
