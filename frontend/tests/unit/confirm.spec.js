import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'

/*
 * 确认框统一入口：点「取消」是 reject，必须接住。
 * 不接住就会留下一条未处理的 Promise 拒绝——控制台报错，还分不清是操作失败还是用户自己取消。
 */

vi.mock('element-plus', () => ({
  ElMessageBox: { confirm: vi.fn() }
}))

import { ElMessageBox } from 'element-plus'
import { askConfirm } from '../../src/utils/confirm'

beforeEach(() => {
  vi.clearAllMocks()
})

afterEach(() => {
  vi.restoreAllMocks()
})

describe('askConfirm', () => {
  it('点确定：返回 true，参数原样交给确认框', async () => {
    ElMessageBox.confirm.mockResolvedValueOnce('confirm')
    const ok = await askConfirm('要停用吗', '停用对象', { type: 'warning' })
    expect(ok).toBe(true)
    expect(ElMessageBox.confirm).toHaveBeenCalledWith('要停用吗', '停用对象', { type: 'warning' })
  })

  it('点取消（reject）：返回 false，且不把拒绝抛出去', async () => {
    ElMessageBox.confirm.mockRejectedValueOnce('cancel')
    await expect(askConfirm('要停用吗', '停用对象', {})).resolves.toBe(false)
  })

  it('确认框自身报错也当没确认，不阻断调用方的后续流程', async () => {
    ElMessageBox.confirm.mockRejectedValueOnce(new Error('boom'))
    await expect(askConfirm('x', 'y')).resolves.toBe(false)
  })
})
