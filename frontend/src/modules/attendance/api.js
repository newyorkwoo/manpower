import apiClient from '../../shared/api/client'

export function fetchMyLocations() {
  return apiClient.get('/api/my-locations/')
}

export function fetchPunchRecords(params) {
  return apiClient.get('/api/punch-records/', { params })
}

export function submitPunch(payload) {
  return apiClient.post('/api/punch/', payload)
}

export function reviewPunchRecord(id, note) {
  return apiClient.post(`/api/punch-records/${id}/review/`, { note })
}

export function fetchPunchCorrections() {
  return apiClient.get('/api/punch-corrections/')
}

export function createPunchCorrection(payload) {
  return apiClient.post('/api/punch-corrections/', payload)
}
