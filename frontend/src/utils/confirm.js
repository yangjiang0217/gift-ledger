/*
 * 确认框的统一入口。Element 的 ElMessageBox.confirm 在用户点「取消」时是 reject，
 * 各处直接 await 会把「用户自己取消」变成一条未处理的 Promise 拒绝：
 * 控制台报错，也分不清是操作失败还是人家不想做。这里接住，返回 true 才往下执行。
 */
import { ElMessageBox } from 'element-plus'

export async function askConfirm(message, title, options) {
  try {
    await ElMessageBox.confirm(message, title, options)
    return true
  } catch (e) {
    return false
  }
}
