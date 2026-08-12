<script setup>
import { ref } from 'vue'
import ReportPanel from '../components/ReportPanel.vue'
import { REPORT_ENDPOINTS } from '../api'

const TABS = [
  { key: 'attendance', label: '出勤月報表' },
  { key: 'overtime', label: '加班費對接' },
  { key: 'leave', label: '特休餘額' },
]

const activeTab = ref('attendance')

const now = new Date()
const yearMonthFilters = [
  { key: 'year', label: '年', type: 'number', default: () => now.getFullYear() },
  { key: 'month', label: '月', type: 'number', inputProps: { min: 1, max: 12 }, default: () => now.getMonth() + 1 },
]

const monthlyAttendanceColumns = [
  { key: 'employee_no', label: '員工編號' },
  { key: 'name', label: '姓名' },
  { key: 'department', label: '部門' },
  { key: 'work_days', label: '出勤天數' },
  { key: 'anomaly_count', label: '異常次數' },
  { key: 'overtime_hours', label: '加班時數' },
  { key: 'leave_days', label: '請假天數' },
]

const overtimePayrollColumns = [
  { key: 'employee_no', label: '員工編號' },
  { key: 'name', label: '姓名' },
  { key: 'date', label: '日期' },
  { key: 'start_time', label: '時間', format: (_, row) => `${row.start_time} ~ ${row.end_time}` },
  { key: 'hours', label: '時數' },
  { key: 'day_type', label: '日別' },
  { key: 'total_pay_multiplier', label: '費率倍數' },
]

const leaveBalanceColumns = [
  { key: 'employee_no', label: '員工編號' },
  { key: 'name', label: '姓名' },
  { key: 'leave_type', label: '假別' },
  { key: 'period_start', label: '期間', format: (_, row) => `${row.period_start} ~ ${row.period_end}` },
  { key: 'granted_days', label: '核發天數' },
  { key: 'used_days', label: '已用天數' },
  { key: 'remaining_days', label: '剩餘天數' },
]

const asOfFilter = [
  { key: 'as_of', label: '查詢基準日', type: 'date', default: () => new Date().toISOString().slice(0, 10) },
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
      v-if="activeTab === 'attendance'"
      title="出勤月報表"
      :endpoint="REPORT_ENDPOINTS.monthlyAttendance"
      :columns="monthlyAttendanceColumns"
      :filters="yearMonthFilters"
      row-key="employee_id"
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
