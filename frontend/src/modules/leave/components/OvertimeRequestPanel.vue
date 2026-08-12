<script setup>
import { onMounted, ref } from 'vue'
import DataTable from '../../../shared/components/DataTable.vue'
import StatusBadge from '../../../shared/components/StatusBadge.vue'
import { REQUEST_STATUS_BADGE, REQUEST_STATUS_LABELS } from '../../../shared/constants/statusLabels'
import * as leaveApi from '../api'

const DAY_TYPES = [
  { value: 'WORKDAY', label: '平日' },
  { value: 'REST_DAY', label: '休息日' },
  { value: 'HOLIDAY', label: '國定假日/例假' },
]

const requests = ref([])
const form = ref({ date: '', startTime: '', endTime: '', hours: '', dayType: '', reason: '' })
const submitting = ref(false)
const error = ref('')

async function loadRequests() {
  const response = await leaveApi.fetchOvertimeRequests()
  requests.value = response.data.content
}

async function handleSubmit() {
  error.value = ''
  submitting.value = true
  try {
    await leaveApi.createOvertimeRequest(form.value)
    form.value = { date: '', startTime: '', endTime: '', hours: '', dayType: '', reason: '' }
    await loadRequests()
  } catch (err) {
    error.value = err.response?.data?.detail || '送出失敗，請確認欄位內容。'
  } finally {
    submitting.value = false
  }
}

function dayTypeLabel(value) {
  return DAY_TYPES.find((d) => d.value === value)?.label || value
}

onMounted(loadRequests)
</script>

<template>
  <div class="stack">
    <form class="card" @submit.prevent="handleSubmit">
      <h3>申請加班</h3>
      <div class="field">
        <label for="ot-date">日期</label>
        <input id="ot-date" v-model="form.date" type="date" required />
      </div>
      <div class="row">
        <div class="field" style="flex: 1">
          <label for="ot-start">開始時間</label>
          <input id="ot-start" v-model="form.startTime" type="time" required />
        </div>
        <div class="field" style="flex: 1">
          <label for="ot-end">結束時間</label>
          <input id="ot-end" v-model="form.endTime" type="time" required />
        </div>
      </div>
      <div class="field">
        <label for="ot-hours">時數</label>
        <input id="ot-hours" v-model="form.hours" type="number" step="0.5" min="0.5" required />
      </div>
      <div class="field">
        <label for="ot-day-type">日別</label>
        <select id="ot-day-type" v-model="form.dayType" required>
          <option value="" disabled>請選擇日別</option>
          <option v-for="d in DAY_TYPES" :key="d.value" :value="d.value">{{ d.label }}</option>
        </select>
      </div>
      <div class="field">
        <label for="ot-reason">事由</label>
        <textarea id="ot-reason" v-model="form.reason"></textarea>
      </div>
      <p v-if="error" class="error-text">{{ error }}</p>
      <button class="btn btn-primary" type="submit" :disabled="submitting">送出申請</button>
    </form>

    <div class="card">
      <h3>我的加班申請</h3>
      <DataTable
        :columns="[
          { key: 'date', label: '日期' },
          { key: 'time', label: '時間' },
          { key: 'hours', label: '時數' },
          { key: 'dayType', label: '日別' },
          { key: 'totalPayMultiplier', label: '費率倍數' },
          { key: 'status', label: '狀態' },
        ]"
        :rows="requests"
        empty-text="尚無加班申請。"
      >
        <template #cell-time="{ row }">{{ row.startTime }} ~ {{ row.endTime }}</template>
        <template #cell-dayType="{ value }">{{ dayTypeLabel(value) }}</template>
        <template #cell-totalPayMultiplier="{ value }">{{ value ?? '—' }}</template>
        <template #cell-status="{ row }">
          <StatusBadge :status="row.status" :labels="REQUEST_STATUS_LABELS" :badge-classes="REQUEST_STATUS_BADGE" />
        </template>
      </DataTable>
    </div>
  </div>
</template>
