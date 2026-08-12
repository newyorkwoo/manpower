<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import DataTable from '../../../shared/components/DataTable.vue'
import StatusBadge from '../../../shared/components/StatusBadge.vue'
import { REQUEST_STATUS_BADGE, REQUEST_STATUS_LABELS } from '../../../shared/constants/statusLabels'
import * as leaveApi from '../api'

const leaveTypes = ref([])
const requests = ref([])
const form = ref({ leaveTypeId: '', startDate: '', endDate: '', reason: '' })
const previewDays = ref(null)
const previewError = ref('')
const submitting = ref(false)
const error = ref('')

const leaveTypeName = computed(() => (id) => leaveTypes.value.find((lt) => lt.id === id)?.name || '—')

async function loadLeaveTypes() {
  const response = await leaveApi.fetchLeaveTypes()
  leaveTypes.value = response.data
}

async function loadRequests() {
  const response = await leaveApi.fetchLeaveRequests()
  requests.value = response.data.content
}

async function updatePreviewDays() {
  previewError.value = ''
  previewDays.value = null
  const { startDate, endDate } = form.value
  if (!startDate || !endDate) return
  if (endDate < startDate) {
    previewError.value = '結束日期不可早於起始日期。'
    return
  }
  try {
    const response = await leaveApi.calculateLeaveDays(startDate, endDate)
    previewDays.value = response.data.days
    if (previewDays.value <= 0) {
      previewError.value = '所選期間內沒有需請假的工作日（皆為例假、休息日或國定假日）。'
    }
  } catch {
    previewError.value = '天數試算失敗。'
  }
}

watch(() => [form.value.startDate, form.value.endDate], updatePreviewDays)

async function handleSubmit() {
  error.value = ''
  submitting.value = true
  try {
    const { leaveTypeId, startDate, endDate, reason } = form.value
    await leaveApi.createLeaveRequest({ leaveTypeId, startDate, endDate, reason })
    form.value = { leaveTypeId: '', startDate: '', endDate: '', reason: '' }
    previewDays.value = null
    await loadRequests()
  } catch (err) {
    error.value = err.response?.data?.detail || '送出失敗，請確認欄位內容。'
  } finally {
    submitting.value = false
  }
}

onMounted(() => {
  loadLeaveTypes()
  loadRequests()
})
</script>

<template>
  <div class="stack">
    <form class="card" @submit.prevent="handleSubmit">
      <h3>申請請假</h3>
      <div class="field">
        <label for="leave-type">假別</label>
        <select id="leave-type" v-model="form.leaveTypeId" required>
          <option value="" disabled>請選擇假別</option>
          <option v-for="lt in leaveTypes" :key="lt.id" :value="lt.id">{{ lt.name }}</option>
        </select>
      </div>
      <div class="row">
        <div class="field" style="flex: 1">
          <label for="start-date">起始日期</label>
          <input id="start-date" v-model="form.startDate" type="date" required />
        </div>
        <div class="field" style="flex: 1">
          <label for="end-date">結束日期</label>
          <input id="end-date" v-model="form.endDate" type="date" required />
        </div>
      </div>
      <div class="field">
        <label>天數（自動試算，已扣除例假、休息日與國定假日）</label>
        <p v-if="previewDays !== null" class="muted">{{ previewDays }} 天</p>
        <p v-else-if="previewError" class="error-text">{{ previewError }}</p>
        <p v-else class="muted">請先選擇起訖日期。</p>
      </div>
      <div class="field">
        <label for="reason">事由</label>
        <textarea id="reason" v-model="form.reason"></textarea>
      </div>
      <p v-if="error" class="error-text">{{ error }}</p>
      <button class="btn btn-primary" type="submit" :disabled="submitting || !previewDays">送出申請</button>
    </form>

    <div class="card">
      <h3>我的請假申請</h3>
      <DataTable
        :columns="[
          { key: 'leaveTypeId', label: '假別' },
          { key: 'period', label: '期間' },
          { key: 'days', label: '天數' },
          { key: 'status', label: '狀態' },
        ]"
        :rows="requests"
        empty-text="尚無請假申請。"
      >
        <template #cell-leaveTypeId="{ value }">{{ leaveTypeName(value) }}</template>
        <template #cell-period="{ row }">{{ row.startDate }} ~ {{ row.endDate }}</template>
        <template #cell-status="{ row }">
          <StatusBadge :status="row.status" :labels="REQUEST_STATUS_LABELS" :badge-classes="REQUEST_STATUS_BADGE" />
        </template>
      </DataTable>
    </div>
  </div>
</template>
