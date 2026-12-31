import { describe, it, expect } from 'vitest'
import {
  BUILTIN_ADMIN,
  isBuiltinUser,
  canToggleUser,
  canResetUserPassword,
  roleLockedFor,
  userSnapshot,
  isUserDirty,
  selfPwdHint,
  roleText
} from '../../src/utils/userRules'

/* 账号维护口径：谁能停用、谁能重置、编辑算不算改动、本人改密码去哪 */

describe('内置管理员', () => {
  it('账号名 admin 就是内置，别的不是', () => {
    expect(BUILTIN_ADMIN).toBe('admin')
    expect(isBuiltinUser({ username: 'admin' })).toBe(true)
    expect(isBuiltinUser({ username: 'Admin' })).toBe(false)
    expect(isBuiltinUser(null)).toBe(false)
  })

  it('内置管理员的角色固定，不给换', () => {
    expect(roleLockedFor({ id: 1, username: 'admin' })).toBe(true)
    // 新建表单也写着 admin 这个账号名时不算锁定（还没 id）
    expect(roleLockedFor({ id: null, username: 'admin' })).toBe(false)
    expect(roleLockedFor({ id: 2, username: 'luru' })).toBe(false)
  })
})

describe('停用与重置密码的权限', () => {
  it('自己与内置管理员都停用不掉', () => {
    expect(canToggleUser({ id: 2, username: 'luru' }, 2)).toBe(false)
    expect(canToggleUser({ id: 1, username: 'admin' }, 2)).toBe(false)
    expect(canToggleUser({ id: 3, username: 'zhidu' }, 2)).toBe(true)
  })

  it('id 类型不一致也认得是同一个人（后端给数字、本地存字符串）', () => {
    expect(canToggleUser({ id: 3, username: 'zhidu' }, '3')).toBe(false)
    expect(canResetUserPassword({ id: 3, username: 'zhidu' }, '3')).toBe(false)
  })

  it('本人不给重置：改自己的密码要走填原密码那条路', () => {
    expect(canResetUserPassword({ id: 2 }, 2)).toBe(false)
    expect(canResetUserPassword({ id: 3 }, 2)).toBe(true)
    expect(canResetUserPassword(null, 2)).toBe(false)
  })
})

describe('编辑「改没改」', () => {
  const origin = userSnapshot({ realName: '妈妈', role: 'normal' })

  it('新建算改动，没快照也算改动（别把真改动挡掉）', () => {
    expect(isUserDirty({ id: null }, null)).toBe(true)
    expect(isUserDirty({ id: 2, realName: '妈妈', role: 'normal' }, null)).toBe(true)
  })

  it('姓名与角色都没动不算改动；只改空格也不算', () => {
    expect(isUserDirty({ id: 2, realName: '妈妈', role: 'normal' }, origin)).toBe(false)
    expect(isUserDirty({ id: 2, realName: ' 妈妈 ', role: 'normal' }, origin)).toBe(false)
  })

  it('改姓名或改角色都算改动', () => {
    expect(isUserDirty({ id: 2, realName: '妈妈（改）', role: 'normal' }, origin)).toBe(true)
    expect(isUserDirty({ id: 2, realName: '妈妈', role: 'viewer' }, origin)).toBe(true)
  })

  it('快照只留姓名与角色，账号名不参与比较', () => {
    expect(userSnapshot({ username: 'luru', realName: '妈妈', role: 'normal' })).toEqual({
      realName: '妈妈',
      role: 'normal'
    })
  })
})

describe('文案', () => {
  it('改自己密码的入口按端分开说', () => {
    expect(selfPwdHint(true)).toContain('我的 → 登录密码')
    expect(selfPwdHint(false)).toContain('右上角账号 →「改密码」')
  })

  it('角色文案：三类有中文，未知角色原样给', () => {
    expect(roleText('admin')).toBe('管理员')
    expect(roleText('normal')).toBe('录入')
    expect(roleText('viewer')).toBe('只读')
    expect(roleText('guest')).toBe('guest')
  })
})
