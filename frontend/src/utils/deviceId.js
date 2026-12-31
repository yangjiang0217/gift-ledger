/**
 * 设备标识：登录限速用来在同一出口 IP 下区分不同设备。
 *
 * 为什么不用 IP：家用宽带、反向代理、隧道、运营商基站都会让 IP 变成一大群人共用的地址，
 * 而且 X-Forwarded-For 客户端能伪造。为什么不用浏览器指纹：指纹挡不住脚本撞库（curl 根本不跑 JS），
 * 浏览器抗指纹化还会让同一台设备的值漂移。所以用一个自己生成、自己保存的随机串。
 *
 * 取值优先级：localStorage 里已有的 → 新生成一个 UUID 存下来。
 * 这个值可以被伪造或清空，但限速本身只是抬高暴力破解成本，不是鉴权，够用。
 */
const KEY = 'gl-device-id'

function randomId() {
  if (window.crypto?.randomUUID) {
    return window.crypto.randomUUID()
  }
  // 老浏览器兜底：取随机字节转十六进制，长度与 UUID 一致
  const bytes = new Uint8Array(16)
  if (window.crypto?.getRandomValues) {
    window.crypto.getRandomValues(bytes)
  } else {
    for (let i = 0; i < bytes.length; i++) bytes[i] = Math.floor(Math.random() * 256)
  }
  const hex = Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('')
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`
}

export function getDeviceId() {
  try {
    const saved = localStorage.getItem(KEY)
    if (saved) return saved
    const id = randomId()
    localStorage.setItem(KEY, id)
    return id
  } catch (e) {
    // 隐私模式下 localStorage 可能不可写，退化成每次新标识，别让登录整个挂掉
    return randomId()
  }
}
