import apiClient from '../../shared/api/client'

export function login(employeeNo, password, mfaCode) {
  const payload = { employeeNo, password }
  if (mfaCode) payload.mfaCode = mfaCode
  return apiClient.post('/api/auth/token', payload)
}

export function fetchMe() {
  return apiClient.get('/api/auth/me')
}

export function acknowledgePrivacyNotice(version) {
  return apiClient.post('/api/auth/privacy-notice/ack', { version })
}

export function mfaSetup() {
  return apiClient.post('/api/auth/mfa/setup')
}

export function mfaConfirm(secret, code) {
  return apiClient.post('/api/auth/mfa/confirm', { secret, code })
}

export function mfaDisable(password) {
  return apiClient.post('/api/auth/mfa/disable', { password })
}
