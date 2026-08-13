// 三份報表端點路徑集中定義，ReportsView.vue 組裝 ReportPanel 設定時引用，
// 不必在畫面層各自硬編路徑字串。
export const REPORT_ENDPOINTS = {
  dailyAttendance: '/api/reports/daily-attendance',
  monthlyAttendance: '/api/reports/monthly-attendance',
  overtimePayroll: '/api/reports/overtime-payroll',
  leaveBalances: '/api/reports/leave-balances',
}
