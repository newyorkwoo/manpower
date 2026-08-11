import axios from 'axios'

const ACCESS_KEY = 'manpower_access_token'
const REFRESH_KEY = 'manpower_refresh_token'

const apiClient = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || 'http://localhost:8000',
})

apiClient.interceptors.request.use((config) => {
  const token = localStorage.getItem(ACCESS_KEY)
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
      const refreshToken = localStorage.getItem(REFRESH_KEY)

      if (refreshToken) {
        try {
          refreshPromise =
            refreshPromise ||
            axios.post(`${apiClient.defaults.baseURL}/api/auth/token/refresh/`, { refresh: refreshToken })
          const { data } = await refreshPromise
          refreshPromise = null
          localStorage.setItem(ACCESS_KEY, data.access)
          config.headers.Authorization = `Bearer ${data.access}`
          return apiClient(config)
        } catch (refreshError) {
          refreshPromise = null
          localStorage.removeItem(ACCESS_KEY)
          localStorage.removeItem(REFRESH_KEY)
          window.location.href = '/login'
          return Promise.reject(refreshError)
        }
      }
      window.location.href = '/login'
    }

    return Promise.reject(error)
  },
)

export default apiClient
export { ACCESS_KEY, REFRESH_KEY }
