import { defineStore } from 'pinia'
import apiClient, { ACCESS_KEY, REFRESH_KEY } from '../api/client'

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
    isManager: (state) => (state.me?.active_roles || []).some((role) => MANAGER_ROLES.includes(role.role)),
    isAdmin: (state) => (state.me?.active_roles || []).some((role) => ADMIN_ROLES.includes(role.role)),
    displayName: (state) => state.me?.employee?.name || state.me?.employee_no || '',
    departmentName: (state) => state.me?.employee?.department || '',
    needsPrivacyNoticeAck: (state) =>
      !!state.me && state.me.privacy_notice_ack_version !== state.me.privacy_notice_current_version,
  },

  actions: {
    async login(employeeNo, password, mfaCode) {
      const payload = { employee_no: employeeNo, password }
      if (mfaCode) payload.mfa_code = mfaCode
      const response = await apiClient.post('/api/auth/token/', payload)
      this._setTokens(response.data.access, response.data.refresh)
      await this.fetchMe()
    },

    async fetchMe() {
      const response = await apiClient.get('/api/auth/me/')
      this.me = response.data
      this.meLoaded = true
    },

    async acknowledgePrivacyNotice() {
      const response = await apiClient.post('/api/auth/privacy-notice/ack/')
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
