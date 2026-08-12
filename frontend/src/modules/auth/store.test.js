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
    authApi.login.mockResolvedValue({ data: { accessToken: 'access-token', refreshToken: 'refresh-token' } })
    authApi.fetchMe.mockResolvedValue({ data: { employeeNo: 'E001', activeRoles: [] } })

    const auth = useAuthStore()
    await auth.login('E001', 'pw')

    expect(auth.accessToken).toBe('access-token')
    expect(auth.isAuthenticated).toBe(true)
    expect(auth.meLoaded).toBe(true)
    // 仍會寫入 localStorage 供頁面重整後還原，但這是持久化，不是 client.js 攔截器
    // 讀取的來源——攔截器透過 configureAuthHooks 讀的是這個 store 的 reactive state。
    expect(localStorage.getItem('manpower_access_token')).toBe('access-token')
  })

  it('isManager/isAdmin are derived from activeRoles (a plain string array, not the old {role} object array)', () => {
    const auth = useAuthStore()

    auth.me = { activeRoles: ['DEPT_MANAGER'] }
    expect(auth.isManager).toBe(true)
    expect(auth.isAdmin).toBe(false)

    auth.me = { activeRoles: ['SUPER_ADMIN'] }
    expect(auth.isManager).toBe(true)
    expect(auth.isAdmin).toBe(true)

    auth.me = { activeRoles: ['EMPLOYEE'] }
    expect(auth.isManager).toBe(false)
  })

  it('displayName/departmentName read from the nested employee object', () => {
    const auth = useAuthStore()

    auth.me = { employeeNo: 'E001', employee: { name: '王小明', departmentName: 'Engineering' } }
    expect(auth.displayName).toBe('王小明')
    expect(auth.departmentName).toBe('Engineering')

    // employee is nullable (admin-only accounts have no onboarded employee record)
    auth.me = { employeeNo: 'E002', employee: null }
    expect(auth.displayName).toBe('E002')
    expect(auth.departmentName).toBe('')
  })

  it('logout clears reactive state and localStorage together', async () => {
    authApi.login.mockResolvedValue({ data: { accessToken: 'a', refreshToken: 'r' } })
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

    auth.me = { privacyNoticeAckVersion: '2025-01-01', privacyNoticeCurrentVersion: '2026-01-01' }
    expect(auth.needsPrivacyNoticeAck).toBe(true)

    auth.me = { privacyNoticeAckVersion: '2026-01-01', privacyNoticeCurrentVersion: '2026-01-01' }
    expect(auth.needsPrivacyNoticeAck).toBe(false)
  })

  it('acknowledgePrivacyNotice sends the current version from me (server needs to know which version was accepted)', async () => {
    authApi.acknowledgePrivacyNotice.mockResolvedValue({
      data: { privacyNoticeAckVersion: '2026-01-01', privacyNoticeCurrentVersion: '2026-01-01' },
    })
    const auth = useAuthStore()
    auth.me = { privacyNoticeAckVersion: '2025-01-01', privacyNoticeCurrentVersion: '2026-01-01' }

    await auth.acknowledgePrivacyNotice()

    expect(authApi.acknowledgePrivacyNotice).toHaveBeenCalledWith('2026-01-01')
    expect(auth.needsPrivacyNoticeAck).toBe(false)
  })
})
