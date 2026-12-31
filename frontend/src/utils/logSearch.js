/**
 * 日志页搜索框提示词。
 *
 * 提示词只能写后端真正参与模糊匹配的字段，写多了就是「立不了的承诺」：
 * 业务日志靠编号认对象（对象#2、记录#15），登录日志里只有账号、姓名和 IP。
 * 手机端窄，用「/」分隔省一行。
 */
export function logKeyPlaceholder(type, isPhone) {
  if (type === 'auth') return isPhone ? '搜账号/姓名/IP' : '搜账号、姓名或 IP'
  return isPhone ? '搜编号/姓名/详情' : '搜编号、姓名或详情'
}
