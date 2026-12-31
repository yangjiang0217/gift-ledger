// 组件测试的环境垫子：happy-dom 不做真实布局，el-form 的 label-width="auto" 量出来是 NaN，
// Element 会刷一堆「[ElForm] unexpected width NaN」警告。它跟被测逻辑无关，
// 这里只吞这一类噪音，其它警告照常打出来。
const origWarn = console.warn
console.warn = (...args) => {
  if (String(args[0] || '').includes('unexpected width')) return
  origWarn(...args)
}
