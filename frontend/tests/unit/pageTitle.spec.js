import { describe, expect, test } from 'vitest'
import { clearPageTitle, pageTitleOverride, setPageTitle } from '../../src/utils/pageTitle'

// 顶栏标题默认取路由 meta.title；日志页这种有子标签的页面在切换时覆盖，离开时必须还原
describe('顶栏标题覆盖', () => {
  test('设置与还原', () => {
    clearPageTitle()
    expect(pageTitleOverride.value).toBe('')

    setPageTitle('登录记录')
    expect(pageTitleOverride.value).toBe('登录记录')

    setPageTitle('操作日志')
    expect(pageTitleOverride.value).toBe('操作日志')

    clearPageTitle()
    expect(pageTitleOverride.value).toBe('')
  })
})
