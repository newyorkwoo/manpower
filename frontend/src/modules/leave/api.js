import apiClient from '../../shared/api/client'

// /api/leave-types 回傳未分頁的純陣列（參考資料本來就短，不需要分頁）。
export function fetchLeaveTypes() {
  return apiClient.get('/api/leave-types')
}

export function fetchLeaveRequests() {
  return apiClient.get('/api/leave-requests')
}

export function calculateLeaveDays(startDate, endDate) {
  return apiClient.get('/api/leave-requests/calculate-days', {
    params: { startDate, endDate },
  })
}

export function createLeaveRequest(payload) {
  return apiClient.post('/api/leave-requests', payload)
}

export function fetchOvertimeRequests() {
  return apiClient.get('/api/overtime-requests')
}

export function createOvertimeRequest(payload) {
  return apiClient.post('/api/overtime-requests', payload)
}
