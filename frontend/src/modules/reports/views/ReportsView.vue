<script setup>
import { ref } from 'vue'
import ReportPanel from '../components/ReportPanel.vue'
import { REPORT_ENDPOINTS } from '../api'

const TABS = [
  { key: 'daily', label: '出勤日報表' },
  { key: 'attendance', label: '出勤月報表' },
  { key: 'overtime', label: '加班費對接' },
  { key: 'leave', label: '特休餘額' },
]

const activeTab = ref('daily')

// Local calendar date as yyyy-mm-dd -- NOT toISOString().slice(0, 10), which converts to
// UTC and reports yesterday's date between local midnight and 08:00 in Asia/Taipei (UTC+8).
function todayLocalDate() {
  const d = new Date()
  const year = d.getFullYear()
  const month = String(d.getMonth() + 1).padStart(2, '0')
  const day = String(d.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

const now = new Date()
const today = todayLocalDate()
const yearMonthFilters = [
  { key: 'year', label: '年', type: 'number', default: () => now.getFullYear() },
  { key: 'month', label: '月', type: 'number', inputProps: { min: 1, max: 12 }, default: () => now.getMonth() + 1 },
]

const dateRangeFilters = [
  { key: 'startDate', label: '開始日期', type: 'date', default: () => today },
  { key: 'endDate', label: '結束日期', type: 'date', default: () => today },
]

function formatTime(value) {
  if (!value) {
    return '—'
  }
  return new Date(value).toLocaleTimeString('zh-TW', { hour: '2-digit', minute: '2-digit', hour12: false })
}

const dailyAttendanceColumns = [
  { key: 'employeeNo', label: '員工編號' },
  { key: 'name', label: '姓名' },
  { key: 'department', label: '部門' },
  { key: 'date', label: '日期' },
  { key: 'clockInTime', label: '上班時間', format: (value) => formatTime(value) },
  { key: 'clockOutTime', label: '下班時間', format: (value) => formatTime(value) },
  { key: 'workedHours', label: '工時', format: (value) => value ?? '—' },
  { key: 'anomalyCount', label: '異常次數' },
]

const monthlyAttendanceColumns = [
  { key: 'employeeNo', label: '員工編號' },
  { key: 'name', label: '姓名' },
  { key: 'department', label: '部門' },
  { key: 'workDays', label: '出勤天數' },
  { key: 'anomalyCount', label: '異常次數' },
  { key: 'overtimeHours', label: '加班時數' },
  { key: 'leaveDays', label: '請假天數' },
]

const overtimePayrollColumns = [
  { key: 'employeeNo', label: '員工編號' },
  { key: 'name', label: '姓名' },
  { key: 'date', label: '日期' },
  { key: 'startTime', label: '時間', format: (_, row) => `${row.startTime} ~ ${row.endTime}` },
  { key: 'hours', label: '時數' },
  { key: 'dayType', label: '日別' },
  { key: 'totalPayMultiplier', label: '費率倍數' },
]

const leaveBalanceColumns = [
  { key: 'employeeNo', label: '員工編號' },
  { key: 'name', label: '姓名' },
  { key: 'leaveType', label: '假別' },
  { key: 'periodStart', label: '期間', format: (_, row) => `${row.periodStart} ~ ${row.periodEnd}` },
  { key: 'grantedDays', label: '核發天數' },
  { key: 'usedDays', label: '已用天數' },
  { key: 'remainingDays', label: '剩餘天數' },
]

const asOfFilter = [
  { key: 'asOf', label: '查詢基準日', type: 'date', default: () => todayLocalDate() },
]
</script>

<template>
  <div class="stack">
    <div class="tabs">
      <button
        v-for="tab in TABS"
        :key="tab.key"
        class="tab-btn"
        :class="{ active: activeTab === tab.key }"
        type="button"
        @click="activeTab = tab.key"
      >
        {{ tab.label }}
      </button>
    </div>

    <ReportPanel
      v-if="activeTab === 'daily'"
      title="出勤日報表"
      description="依日期區間列出每位同仁每天的上下班時間、工時與異常次數，只列出當天有打卡紀錄的人。"
      :endpoint="REPORT_ENDPOINTS.dailyAttendance"
      :columns="dailyAttendanceColumns"
      :filters="dateRangeFilters"
      export-filename-prefix="daily-attendance"
      empty-text="此區間內沒有可見的打卡紀錄。"
    />
    <ReportPanel
      v-else-if="activeTab === 'attendance'"
      title="出勤月報表"
      :endpoint="REPORT_ENDPOINTS.monthlyAttendance"
      :columns="monthlyAttendanceColumns"
      :filters="yearMonthFilters"
      row-key="employeeId"
      export-filename-prefix="monthly-attendance"
    />
    <ReportPanel
      v-else-if="activeTab === 'overtime'"
      title="加班費對接報表"
      description="僅列出已核准的加班申請，費率倍數依勞基法最低標準送出當下計算存檔。"
      :endpoint="REPORT_ENDPOINTS.overtimePayroll"
      :columns="overtimePayrollColumns"
      :filters="yearMonthFilters"
      export-filename-prefix="overtime-payroll"
      empty-text="此區間內沒有已核准的加班申請。"
    />
    <ReportPanel
      v-else-if="activeTab === 'leave'"
      title="特休（及各假別）餘額報表"
      :endpoint="REPORT_ENDPOINTS.leaveBalances"
      :columns="leaveBalanceColumns"
      :filters="asOfFilter"
      export-filename-prefix="leave-balances"
      empty-text="查無資料。"
    />
  </div>
</template>

<style scoped>
.tabs {
  display: flex;
  gap: 0.5rem;
}

.tab-btn {
  padding: 0.6em 1.4em;
  border-radius: var(--radius-sm);
  border: 1px solid var(--border);
  background: white;
  cursor: pointer;
  font-weight: 600;
  color: var(--text-muted);
}

.tab-btn.active {
  background: var(--color-champagne-deep);
  color: white;
  border-color: transparent;
}
</style>
