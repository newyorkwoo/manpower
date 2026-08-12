import apiClient from '../../shared/api/client'

export function listDataSubjectRequests() {
  return apiClient.get('/api/data-subject-requests/')
}

export function createDataSubjectRequest(payload) {
  return apiClient.post('/api/data-subject-requests/', payload)
}

export function exportMyData() {
  return apiClient.get('/api/my-data/export/')
}
