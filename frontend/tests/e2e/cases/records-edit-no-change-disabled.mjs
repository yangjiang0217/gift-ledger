// 回归：编辑一笔却什么都没改时，保存按钮必须置灰（后端同样判等早退，但界面不该让人白点）。
// 原来的错：保存按钮一直可点，点了弹「保存成功」，日志却什么也没留下。
// 期望：刚打开编辑弹窗时「保存」为 disabled；改了金额后立刻可点。
export const name = 'records-edit-no-change-disabled'
export const title = '往来记录：编辑弹窗没有改动时「保存」置灰，改了就放开'
export const viewport = 'desktop'

const saveState = (page) =>
  page.ev(`(() => {
    const b = [...document.querySelectorAll('.dlg-foot .el-button')].find((x) => x.textContent.trim() === '保存')
    return b ? { disabled: b.disabled || b.classList.contains('is-disabled'), cls: b.className } : null
  })()`)

export default async function run({ page, baseUrl, shots, sleep }) {
  await page.goto(`${baseUrl}/#/records`)
  await sleep(1200)

  const opened = await page.ev(`(() => {
    const btn = [...document.querySelectorAll('.el-table__body .el-button')].find((b) => b.textContent.trim() === '编辑')
    if (!btn) return null
    btn.click()
    return btn.closest('.el-table__row') ? btn.closest('.el-table__row').innerText.slice(0, 40) : 'row'
  })()`)
  if (!opened) throw new Error('列表里没有「编辑」按钮，演示数据或权限不对')
  await sleep(800)

  const before = await saveState(page)
  if (!before) throw new Error('编辑弹窗没有「保存」按钮')
  if (!before.disabled) throw new Error('刚打开编辑弹窗、什么都没改，「保存」却是可点的')

  // 改一下金额（el-input-number 里的原生 input）
  const changed = await page.ev(`(() => {
    const el = document.querySelector('.amount-wrap input')
    if (!el) return null
    const setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set
    el.focus()
    setter.call(el, '888')
    el.dispatchEvent(new Event('input', { bubbles: true }))
    el.dispatchEvent(new Event('change', { bubbles: true }))
    el.blur()
    return el.value
  })()`)
  if (!changed) throw new Error('编辑弹窗里找不到金额输入框')
  await sleep(500)

  const after = await saveState(page)
  if (!after || after.disabled) throw new Error('改了金额之后「保存」还是置灰的，改不动')

  await page.shot(`${shots}/records-edit-dirty.png`)

  // 关掉弹窗，别影响后面的用例
  await page.ev(`[...document.querySelectorAll('.dlg-foot .el-button')].find((x) => x.textContent.trim() === '取消').click()`)
  await sleep(500)
}
