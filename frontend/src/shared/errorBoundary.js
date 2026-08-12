import { ref } from 'vue'

// 100+ 人同時上下班打卡時，若後端在尖峰負載下真的出現未預期例外，使用者應該
// 看到一個能重新載入的錯誤頁，而不是一片空白畫面。app.config.errorHandler
// 只能捕捉到 Vue 元件渲染/生命週期內拋出的例外（不含 Promise rejection、
// 也不含個別 API 呼叫已經用 useApiError 處理掉的錯誤），屬於「最後一道防線」。
export const fatalError = ref(null)

export function reportFatalError(err) {
  console.error(err)
  fatalError.value = err
}
