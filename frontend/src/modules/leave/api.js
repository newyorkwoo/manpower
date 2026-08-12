import apiClient from '../../shared/api/client'

export function fetchLeaveTypes() {
  return apiClient.get('/api/leave-types/')
}

export function fetchLeaveRequests() {
  return apiClient.get('/api/leave-requests/')
}

export function calculateLeaveDays(startDate, endDate) {
  return apiClient.get('/api/leave-requests/calculate-days/', {
    params: { start_date: startDate, end_date: endDate },
  })
}

export function createLeaveRequest(payload) {
  return apiClient.post('/api/leave-requests/', payload)
}

export function fetchOvertimeRequests() {
  return apiClient.get('/api/overtime-requests/')
}

export function createOvertimeRequest(payload) {
  return apiClient.post('/api/overtime-requests/', payload)
}
