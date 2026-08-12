import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('./api', () => ({
  login: vi.fn(),
  fetchMe: vi.fn(),
  acknowledgePrivacyNotice: vi.fn(),
}))

import * as authApi from './api'
import { useAuthStore } from './store'

beforeEach(() => {
  setActivePinia(createPinia())
  localStorage.clear()
  vi.clearAllMocks()
})

describe('auth store', () => {
  it('login stores tokens (single source of truth for the axios interceptor) and loads the current user', async () => {
    authApi.login.mockResolvedValue({ data: { access: 'access-token', refresh: 'refresh-token' } })
    authApi.fetchMe.mockResolvedValue({ data: { employee_no: 'E001', active_roles: [] } })

    const auth = useAuthStore()
    await auth.login('E001', 'pw')

    expect(auth.accessToken).toBe('access-token')
    expect(auth.isAuthenticated).toBe(true)
    expect(auth.meLoaded).toBe(true)
    // 仍會寫入 localStorage 供頁面重整後還原，但這是持久化，不是 client.js 攔截器
    // 讀取的來源——攔截器透過 configureAuthHooks 讀的是這個 store 的 reactive state。
    expect(localStorage.getItem('manpower_access_token')).toBe('access-token')
  })

  it('isManager/isAdmin are derived from active_roles', () => {
    const auth = useAuthStore()

    auth.me = { active_roles: [{ role: 'DEPT_MANAGER' }] }
    expect(auth.isManager).toBe(true)
    expect(auth.isAdmin).toBe(false)

    auth.me = { active_roles: [{ role: 'SUPER_ADMIN' }] }
    expect(auth.isManager).toBe(true)
    expect(auth.isAdmin).toBe(true)

    auth.me = { active_roles: [{ role: 'EMPLOYEE' }] }
    expect(auth.isManager).toBe(false)
  })

  it('logout clears reactive state and localStorage together', async () => {
    authApi.login.mockResolvedValue({ data: { access: 'a', refresh: 'r' } })
    authApi.fetchMe.mockResolvedValue({ data: {} })
    const auth = useAuthStore()
    await auth.login('E001', 'pw')

    auth.logout()

    expect(auth.accessToken).toBeNull()
    expect(auth.isAuthenticated).toBe(false)
    expect(auth.meLoaded).toBe(false)
    expect(localStorage.getItem('manpower_access_token')).toBeNull()
    expect(localStorage.getItem('manpower_refresh_token')).toBeNull()
  })

  it('needsPrivacyNoticeAck compares acknowledged version against the current version', () => {
    const auth = useAuthStore()

    auth.me = { privacy_notice_ack_version: '2025-01-01', privacy_notice_current_version: '2026-01-01' }
    expect(auth.needsPrivacyNoticeAck).toBe(true)

    auth.me = { privacy_notice_ack_version: '2026-01-01', privacy_notice_current_version: '2026-01-01' }
    expect(auth.needsPrivacyNoticeAck).toBe(false)
  })
})
