import apiClient from '../../shared/api/client'

// /api/approval-steps 回傳未分頁純陣列（一個人手上的待簽核項目本來就不會太多）。
export function fetchApprovalSteps() {
  return apiClient.get('/api/approval-steps')
}

export function actOnApprovalStep(id, action, comment) {
  return apiClient.post(`/api/approval-steps/${id}/${action}`, { comment })
}
