import apiClient from '../../shared/api/client'

// /api/data-subject-requests 回傳未分頁的純陣列（DataSubjectRequestController.mine()）。
export function listDataSubjectRequests() {
  return apiClient.get('/api/data-subject-requests')
}

export function createDataSubjectRequest(payload) {
  return apiClient.post('/api/data-subject-requests', payload)
}

export function exportMyData() {
  return apiClient.get('/api/my-data/export')
}
