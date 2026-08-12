import apiClient from '../../shared/api/client'

export function login(employeeNo, password, mfaCode) {
  const payload = { employee_no: employeeNo, password }
  if (mfaCode) payload.mfa_code = mfaCode
  return apiClient.post('/api/auth/token/', payload)
}

export function fetchMe() {
  return apiClient.get('/api/auth/me/')
}

export function acknowledgePrivacyNotice() {
  return apiClient.post('/api/auth/privacy-notice/ack/')
}

export function mfaSetup() {
  return apiClient.post('/api/auth/mfa/setup/')
}

export function mfaConfirm(code) {
  return apiClient.post('/api/auth/mfa/confirm/', { code })
}

export function mfaDisable(password) {
  return apiClient.post('/api/auth/mfa/disable/', { password })
}
