<script setup>
import { ref } from 'vue'
import CorrectionRequestPanel from '../modules/attendance/components/CorrectionRequestPanel.vue'
import LeaveRequestPanel from '../modules/leave/components/LeaveRequestPanel.vue'
import OvertimeRequestPanel from '../modules/leave/components/OvertimeRequestPanel.vue'
import DataPrivacyPanel from '../modules/privacy/components/DataPrivacyPanel.vue'
import SecuritySettingsPanel from '../modules/privacy/components/SecuritySettingsPanel.vue'

const TABS = [
  { key: 'leave', label: '請假' },
  { key: 'overtime', label: '加班' },
  { key: 'correction', label: '補打卡' },
  { key: 'privacy', label: '個人資料' },
  { key: 'security', label: '帳號安全' },
]

const activeTab = ref('leave')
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

    <LeaveRequestPanel v-if="activeTab === 'leave'" />
    <OvertimeRequestPanel v-else-if="activeTab === 'overtime'" />
    <CorrectionRequestPanel v-else-if="activeTab === 'correction'" />
    <DataPrivacyPanel v-else-if="activeTab === 'privacy'" />
    <SecuritySettingsPanel v-else-if="activeTab === 'security'" />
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
