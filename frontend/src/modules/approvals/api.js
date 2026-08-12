import apiClient from '../../shared/api/client'

export function fetchApprovalSteps() {
  return apiClient.get('/api/approval-steps/')
}

export function actOnApprovalStep(id, action, comment) {
  return apiClient.post(`/api/approval-steps/${id}/${action}/`, { comment })
}
