<script setup>
import { ref } from 'vue'
import MonthlyAttendancePanel from '../components/reports/MonthlyAttendancePanel.vue'
import OvertimePayrollPanel from '../components/reports/OvertimePayrollPanel.vue'
import LeaveBalancePanel from '../components/reports/LeaveBalancePanel.vue'

const TABS = [
  { key: 'attendance', label: '出勤月報表' },
  { key: 'overtime', label: '加班費對接' },
  { key: 'leave', label: '特休餘額' },
]

const activeTab = ref('attendance')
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

    <MonthlyAttendancePanel v-if="activeTab === 'attendance'" />
    <OvertimePayrollPanel v-else-if="activeTab === 'overtime'" />
    <LeaveBalancePanel v-else-if="activeTab === 'leave'" />
  </div>
</template>

<style scoped>
.tabs {
  display: flex;
  gap: 0.5rem;
}

.tab-btn {
  padding: 0.6em 1.4em;
  border-radius: 999px;
  border: 1.5px solid var(--border);
  background: white;
  cursor: pointer;
  font-weight: 600;
  color: var(--text-muted);
}

.tab-btn.active {
  background: var(--gradient);
  color: white;
  border-color: transparent;
}
</style>
