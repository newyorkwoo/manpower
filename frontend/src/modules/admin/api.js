import apiClient from '../../shared/api/client'

export function fetchLegalEntities() {
  return apiClient.get('/api/legal-entities')
}

export function fetchDepartments(legalEntityId) {
  return apiClient.get('/api/departments', { params: legalEntityId ? { legalEntityId } : {} })
}

export function fetchHolidays(params) {
  return apiClient.get('/api/holidays', { params })
}

export function createHoliday(payload) {
  return apiClient.post('/api/holidays', payload)
}

export function fetchAdminDataSubjectRequests(params) {
  return apiClient.get('/api/data-subject-requests/admin', { params })
}

export function resolveDataSubjectRequest(id, payload) {
  return apiClient.post(`/api/data-subject-requests/${id}/resolve`, payload)
}

export function fetchLeaveBalances(employeeNo) {
  return apiClient.get('/api/leave-balances', { params: { employeeNo } })
}

export function adjustLeaveBalance(id, payload) {
  return apiClient.post(`/api/leave-balances/${id}/adjust`, payload)
}

export function fetchEmployeeByNo(employeeNo) {
  return apiClient.get('/api/employees', { params: { employeeNo } })
}

export function fetchRoleAssignments(employeeNo) {
  return apiClient.get('/api/role-assignments', { params: { employeeNo } })
}

export function createRoleAssignment(payload) {
  return apiClient.post('/api/role-assignments', payload)
}

export function revokeRoleAssignment(id) {
  return apiClient.delete(`/api/role-assignments/${id}`)
}

export function fetchAuditLogs(params) {
  return apiClient.get('/api/audit-logs', { params })
}
