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

export function createEmployee(payload) {
  return apiClient.post('/api/employees', payload)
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

export function fetchJobGroups() {
  return apiClient.get('/api/job-groups')
}

export function fetchLocations(params) {
  return apiClient.get('/api/locations', { params })
}

export function createLocation(payload) {
  return apiClient.post('/api/locations', payload)
}

export function updateLocation(id, payload) {
  return apiClient.put(`/api/locations/${id}`, payload)
}

export function deactivateLocation(id) {
  return apiClient.delete(`/api/locations/${id}`)
}

export function fetchEmployeeLocationPermissions(locationId) {
  return apiClient.get(`/api/employee-location-permissions/by-location/${locationId}`)
}

export function createEmployeeLocationPermission(payload) {
  return apiClient.post('/api/employee-location-permissions', payload)
}

export function revokeEmployeeLocationPermission(id) {
  return apiClient.post(`/api/employee-location-permissions/${id}/revoke`)
}

export function fetchLocationGroupPermissions(locationId) {
  return apiClient.get('/api/location-group-permissions', { params: { locationId } })
}

export function createLocationGroupPermission(payload) {
  return apiClient.post('/api/location-group-permissions', payload)
}

export function resyncLocationGroupPermission(id) {
  return apiClient.post(`/api/location-group-permissions/${id}/resync`)
}

export function revokeLocationGroupPermission(id) {
  return apiClient.post(`/api/location-group-permissions/${id}/revoke`)
}
