// 請假／加班／補打卡三種「自助申請」共用同一套 PENDING/APPROVED/REJECTED 狀態，
// 舊版在 LeaveRequestPanel/OvertimeRequestPanel/CorrectionRequestPanel 三個檔案
// 裡各自重複定義同一份字典，這裡統一成一份。
export const REQUEST_STATUS_LABELS = {
  PENDING: '審核中',
  APPROVED: '已核准',
  REJECTED: '已駁回',
}

export const REQUEST_STATUS_BADGE = {
  PENDING: 'badge-pending',
  APPROVED: 'badge-approved',
  REJECTED: 'badge-rejected',
}

// 個資權利請求（DataPrivacyPanel）的狀態詞彙與上面的申請流程不同
// （多一個 IN_PROGRESS、且用詞是「受理中」而非「審核中」），刻意不與上面合併，
// 避免把兩種語意不同的狀態硬湊成同一份字典。
export const DATA_SUBJECT_REQUEST_STATUS_LABELS = {
  PENDING: '受理中',
  IN_PROGRESS: '處理中',
  RESOLVED: '已完成',
  REJECTED: '無法受理',
}

export const DATA_SUBJECT_REQUEST_STATUS_BADGE = {
  PENDING: 'badge-pending',
  IN_PROGRESS: 'badge-pending',
  RESOLVED: 'badge-approved',
  REJECTED: 'badge-rejected',
}
