import { afterEach, beforeEach, describe, expect, test } from 'vitest'
import { getDeviceId } from '../../src/utils/deviceId'

// 设备标识只用于登录限速，不是鉴权：同一个浏览器要一直用同一个值，隐私模式下也不能让登录挂掉
const KEY = 'gl-device-id'

function fakeStorage(failWrite = false) {
  const map = new Map()
  return {
    getItem: (k) => (map.has(k) ? map.get(k) : null),
    setItem: (k, v) => {
      if (failWrite) throw new Error('localStorage 不可写')
      map.set(k, v)
    },
    __map: map
  }
}

describe('设备标识', () => {
  beforeEach(() => {
    globalThis.window = { crypto: { randomUUID: () => '11111111-2222-3333-4444-555555555555' } }
    globalThis.localStorage = fakeStorage()
  })

  afterEach(() => {
    delete globalThis.window
    delete globalThis.localStorage
  })

  test('第一次生成并存进 localStorage', () => {
    const id = getDeviceId()
    expect(id).toBe('11111111-2222-3333-4444-555555555555')
    expect(localStorage.getItem(KEY)).toBe(id)
  })

  test('第二次直接复用存下的值，不再重新生成', () => {
    localStorage.setItem(KEY, 'saved-device-id')
    expect(getDeviceId()).toBe('saved-device-id')
  })

  test('没有 UUID 接口时退化成同样长度的十六进制串', () => {
    globalThis.window = { crypto: { getRandomValues: (arr) => arr.fill(0xab) } }
    const id = getDeviceId()
    expect(id).toMatch(/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/)
    expect(id.length).toBe(36)
  })

  test('localStorage 不可写时也能返回一个标识，不让登录整个挂掉', () => {
    globalThis.localStorage = fakeStorage(true)
    expect(() => getDeviceId()).not.toThrow()
    expect(getDeviceId()).toBe('11111111-2222-3333-4444-555555555555')
  })
})
