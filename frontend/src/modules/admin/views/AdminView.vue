<script setup>
import { ref } from 'vue'
import AuditLogAdminPanel from '../components/AuditLogAdminPanel.vue'
import DataSubjectRequestAdminPanel from '../components/DataSubjectRequestAdminPanel.vue'
import EmployeeAdminPanel from '../components/EmployeeAdminPanel.vue'
import HolidayAdminPanel from '../components/HolidayAdminPanel.vue'
import LeaveBalanceAdminPanel from '../components/LeaveBalanceAdminPanel.vue'
import LocationAdminPanel from '../components/LocationAdminPanel.vue'
import RoleAssignmentAdminPanel from '../components/RoleAssignmentAdminPanel.vue'

const TABS = [
  { key: 'employees', label: '員工管理' },
  { key: 'holidays', label: '假日設定' },
  { key: 'privacy-requests', label: '個資請求' },
  { key: 'leave-balances', label: '假別餘額' },
  { key: 'roles', label: '角色權限' },
  { key: 'locations', label: '打卡地點' },
  { key: 'audit-log', label: '稽核紀錄' },
]

const activeTab = ref('employees')
</script>

<template>
  <div class="stack">
    <h2>系統管理</h2>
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

    <EmployeeAdminPanel v-if="activeTab === 'employees'" />
    <HolidayAdminPanel v-else-if="activeTab === 'holidays'" />
    <DataSubjectRequestAdminPanel v-else-if="activeTab === 'privacy-requests'" />
    <LeaveBalanceAdminPanel v-else-if="activeTab === 'leave-balances'" />
    <RoleAssignmentAdminPanel v-else-if="activeTab === 'roles'" />
    <LocationAdminPanel v-else-if="activeTab === 'locations'" />
    <AuditLogAdminPanel v-else-if="activeTab === 'audit-log'" />
  </div>
</template>

<style scoped>
.tabs {
  display: flex;
  gap: 0.5rem;
  flex-wrap: wrap;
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
