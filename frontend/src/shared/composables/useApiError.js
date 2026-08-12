import { ref } from 'vue'

const DEFAULT_MESSAGE = '發生錯誤，請稍後再試。'

// 舊版每個會送出 POST 的元件都各自複製一份
// `err.response?.data?.detail || '<各自的預設訊息>'` 邏輯，統一成一個函式。
export function extractApiErrorMessage(error, fallback = DEFAULT_MESSAGE) {
  return error?.response?.data?.detail || fallback
}

export function useApiError(fallback = DEFAULT_MESSAGE) {
  const error = ref('')

  function setFromError(err, message = fallback) {
    error.value = extractApiErrorMessage(err, message)
  }

  function clear() {
    error.value = ''
  }

  return { error, setFromError, clear }
}
