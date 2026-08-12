import { defineStore } from 'pinia'
import { configureAuthHooks } from '../../shared/api/client'
import * as authApi from './api'

const ACCESS_KEY = 'manpower_access_token'
const REFRESH_KEY = 'manpower_refresh_token'
const MANAGER_ROLES = ['SUPER_ADMIN', 'SYSTEM_ADMIN', 'DEPT_MANAGER']
const ADMIN_ROLES = ['SUPER_ADMIN', 'SYSTEM_ADMIN']

export const useAuthStore = defineStore('auth', {
  state: () => ({
    accessToken: localStorage.getItem(ACCESS_KEY) || null,
    refreshToken: localStorage.getItem(REFRESH_KEY) || null,
    me: null,
    meLoaded: false,
  }),

  getters: {
    isAuthenticated: (state) => !!state.accessToken,
    // activeRoles 是後端回傳的純字串陣列（MeResponse.activeRoles: List<String>），
    // 不是舊版 DRF 的 [{role: '...'}] 物件陣列。
    isManager: (state) => (state.me?.activeRoles || []).some((role) => MANAGER_ROLES.includes(role)),
    isAdmin: (state) => (state.me?.activeRoles || []).some((role) => ADMIN_ROLES.includes(role)),
    displayName: (state) => state.me?.employee?.name || state.me?.employeeNo || '',
    departmentName: (state) => state.me?.employee?.departmentName || '',
    needsPrivacyNoticeAck: (state) =>
      !!state.me && state.me.privacyNoticeAckVersion !== state.me.privacyNoticeCurrentVersion,
  },

  actions: {
    async login(employeeNo, password, mfaCode) {
      const response = await authApi.login(employeeNo, password, mfaCode)
      this._setTokens(response.data.accessToken, response.data.refreshToken)
      await this.fetchMe()
    },

    async fetchMe() {
      const response = await authApi.fetchMe()
      this.me = response.data
      this.meLoaded = true
    },

    async acknowledgePrivacyNotice() {
      const response = await authApi.acknowledgePrivacyNotice(this.me.privacyNoticeCurrentVersion)
      this.me = response.data
    },

    logout() {
      this.accessToken = null
      this.refreshToken = null
      this.me = null
      this.meLoaded = false
      localStorage.removeItem(ACCESS_KEY)
      localStorage.removeItem(REFRESH_KEY)
    },

    _setTokens(access, refresh) {
      this.accessToken = access
      this.refreshToken = refresh
      localStorage.setItem(ACCESS_KEY, access)
      localStorage.setItem(REFRESH_KEY, refresh)
    },
  },
})

// shared/api/client.js 的攔截器需要讀取/更新 token，但刻意不 import 這個 store
// （避免 client.js <-> store.js 循環 import）。這裡在模組載入時註冊一次 hooks；
// hooks 本身是函式參照，真正呼叫 useAuthStore() 是在之後某次 HTTP 請求發生時
// 才執行，那時 Pinia 一定已經透過 main.js 的 app.use(createPinia()) 啟用，
// 讀取的也是同一個 store 實例的 reactive state——不再像舊版那樣，攔截器直接讀
// localStorage、store 又各自維護一份 reactive state，兩份互相靠慣例手動同步。
configureAuthHooks({
  getAccessToken: () => useAuthStore().accessToken,
  getRefreshToken: () => useAuthStore().refreshToken,
  onTokenRefreshed: (access) => {
    const auth = useAuthStore()
    auth.accessToken = access
    localStorage.setItem(ACCESS_KEY, access)
  },
})
