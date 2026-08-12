import { ref } from 'vue'
import { extractApiErrorMessage } from './useApiError'

// loading/error/data 三態的通用包裝，支撐 shared/components/ReportPanel 之外，
// 各請求類面板（請假/加班/補打卡）過去都各自重新實作同一組 ref 與 try/catch，
// 這裡統一成一個 composable。
export function useAsyncResource(fetcher, { fallbackErrorMessage } = {}) {
  const data = ref(null)
  const loading = ref(false)
  const error = ref('')

  async function load(...args) {
    loading.value = true
    error.value = ''
    try {
      data.value = await fetcher(...args)
      return data.value
    } catch (err) {
      error.value = extractApiErrorMessage(err, fallbackErrorMessage)
      return null
    } finally {
      loading.value = false
    }
  }

  return { data, loading, error, load }
}
