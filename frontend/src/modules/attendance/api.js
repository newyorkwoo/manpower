import apiClient from '../../shared/api/client'

// /api/my-locations 回傳一個未分頁的純陣列（MyLocationsController.list()），
// 不像 /api/punch-records 那樣是 Spring Data Page，兩者形狀不同是刻意的：
// 一個人的授權地點清單本來就短，不需要分頁。
export function fetchMyLocations() {
  return apiClient.get('/api/my-locations')
}

export function fetchPunchRecords(params) {
  return apiClient.get('/api/punch-records', { params })
}

export function submitPunch(payload) {
  return apiClient.post('/api/punch', payload)
}

export function reviewPunchRecord(id, note) {
  return apiClient.post(`/api/punch-records/${id}/review`, { note })
}

export function fetchPunchCorrections() {
  return apiClient.get('/api/punch-corrections')
}

export function createPunchCorrection(payload) {
  return apiClient.post('/api/punch-corrections', payload)
}
