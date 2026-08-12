import axios from 'axios'

const apiClient = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || 'http://localhost:8000',
})

// modules/auth/store.js 在應用程式啟動時呼叫 configureAuthHooks() 注入這些函式，
// 讓 axios 攔截器永遠透過同一個來源（Pinia store）讀取/更新 token。
// 舊版的作法是攔截器直接讀 localStorage、store 又各自維護一份 reactive state，
// 兩份互相靠慣例手動同步——這裡刻意不在 client.js 內 import 任何 store
// （避免 api/client.js 與 stores/auth.js 互相 import 造成循環依賴），
// 而是由 store 在啟動時把自己的存取方式注入進來。
let hooks = {
  getAccessToken: () => null,
  getRefreshToken: () => null,
  onTokenRefreshed: () => {},
  onAuthFailure: () => {
    // 重新整理整頁而非用 Vue Router 導頁，是刻意保留的安全做法：
    // 確保所有記憶體中的狀態（Pinia store、元件 state）都被清空，
    // 不會有殘留的已登入畫面片段。
    window.location.href = '/login'
  },
}

export function configureAuthHooks(overrides) {
  hooks = { ...hooks, ...overrides }
}

apiClient.interceptors.request.use((config) => {
  const token = hooks.getAccessToken()
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

let refreshPromise = null

apiClient.interceptors.response.use(
  (response) => response,
  async (error) => {
    const { config, response } = error
    const isAuthEndpoint = config?.url?.includes('/api/auth/token/')

    if (response?.status === 401 && config && !config._retried && !isAuthEndpoint) {
      config._retried = true
      const refreshToken = hooks.getRefreshToken()

      if (refreshToken) {
        try {
          refreshPromise =
            refreshPromise ||
            axios.post(`${apiClient.defaults.baseURL}/api/auth/token/refresh/`, { refresh: refreshToken })
          const { data } = await refreshPromise
          refreshPromise = null
          hooks.onTokenRefreshed(data.access)
          config.headers.Authorization = `Bearer ${data.access}`
          return apiClient(config)
        } catch (refreshError) {
          refreshPromise = null
          hooks.onAuthFailure()
          return Promise.reject(refreshError)
        }
      }
      hooks.onAuthFailure()
    }

    return Promise.reject(error)
  },
)

export default apiClient
