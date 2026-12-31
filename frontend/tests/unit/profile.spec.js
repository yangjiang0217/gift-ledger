import { describe, it, expect } from 'vitest'
import {
  isAdminRole,
  canWriteRole,
  initialOf,
  avatarIsImage,
  avatarPresetOf,
  tabActive,
  isTabPagePath,
  isFillPagePath,
  defaultRecordKind,
  splitTabs
} from '../../src/utils/profile'

/* 登录人与导航口径：权限、头像、底栏高亮、页面类型 */

describe('角色权限', () => {
  it('只有 admin 是管理员', () => {
    expect(isAdminRole('admin')).toBe(true)
    expect(isAdminRole('normal')).toBe(false)
    expect(isAdminRole('')).toBe(false)
  })

  it('只读账号不能写，其它角色都能写', () => {
    expect(canWriteRole('viewer')).toBe(false)
    expect(canWriteRole('normal')).toBe(true)
    expect(canWriteRole('admin')).toBe(true)
    expect(canWriteRole('')).toBe(true)
  })
})

describe('头像', () => {
  it('首字取姓名，没有姓名取账号，都没有给问号', () => {
    expect(initialOf({ realName: '妈妈', username: 'luru' })).toBe('妈')
    expect(initialOf({ username: 'luru' })).toBe('l')
    expect(initialOf({})).toBe('?')
  })

  it('base64 头像才当图片，花色名与空值都不算', () => {
    expect(avatarIsImage('data:image/jpeg;base64,AAAA')).toBe(true)
    expect(avatarIsImage('g3')).toBe(false)
    expect(avatarIsImage('')).toBe(false)
    expect(avatarIsImage(null)).toBe(false)
  })

  it('只认预置花色列表里的值，其它一律当没选', () => {
    const presets = ['g1', 'g2', 'g3']
    expect(avatarPresetOf('g2', presets)).toBe('g2')
    expect(avatarPresetOf('g9', presets)).toBe('')
    expect(avatarPresetOf('data:image/png;base64,AA', presets)).toBe('')
  })
})

describe('底栏高亮', () => {
  it('用户管理挂在「我的」下，借还挂在「记录」下', () => {
    expect(tabActive('/users', '/me')).toBe(true)
    expect(tabActive('/me', '/me')).toBe(true)
    expect(tabActive('/debts', '/records')).toBe(true)
    expect(tabActive('/records', '/records')).toBe(true)
    expect(tabActive('/contacts', '/records')).toBe(false)
  })

  it('其它 Tab 只认自己的路径', () => {
    expect(tabActive('/stats', '/stats')).toBe(true)
    expect(tabActive('/logs', '/stats')).toBe(false)
  })
})

describe('页面类型', () => {
  it('借还虽然不在底栏里也算一级页，二级页才挂返回', () => {
    const tabs = ['/stats', '/records', '/contacts', '/me']
    expect(isTabPagePath('/stats', tabs)).toBe(true)
    expect(isTabPagePath('/debts', tabs)).toBe(true)
    expect(isTabPagePath('/users', tabs)).toBe(false)
    expect(isTabPagePath('/logs', tabs)).toBe(false)
  })

  it('列表页自己滚，要撑满高度；统计页是整页滚', () => {
    expect(isFillPagePath('/records')).toBe(true)
    expect(isFillPagePath('/debts')).toBe(true)
    expect(isFillPagePath('/contacts')).toBe(true)
    expect(isFillPagePath('/logs')).toBe(true)
    expect(isFillPagePath('/stats')).toBe(false)
    expect(isFillPagePath('/me')).toBe(false)
  })

  it('在借还页点记一笔直接进借还档，别的页进人情', () => {
    expect(defaultRecordKind('/debts')).toBe('debt')
    expect(defaultRecordKind('/records')).toBe('gift')
    expect(defaultRecordKind('/')).toBe('gift')
  })
})

describe('底栏左右分栏', () => {
  it('四格时左右各两格', () => {
    const { left, right } = splitTabs(['a', 'b', 'c', 'd'])
    expect(left).toEqual(['a', 'b'])
    expect(right).toEqual(['c', 'd'])
  })

  it('奇数时左边多一格，记账按钮仍落在正中', () => {
    const { left, right } = splitTabs(['a', 'b', 'c'])
    expect(left).toEqual(['a', 'b'])
    expect(right).toEqual(['c'])
  })
})
