<script setup>
import { onMounted, ref } from 'vue'
import apiClient from '../../api/client'

const STATUS_LABELS = { PENDING: '審核中', APPROVED: '已核准', REJECTED: '已駁回' }
const STATUS_BADGE = { PENDING: 'badge-pending', APPROVED: 'badge-approved', REJECTED: 'badge-rejected' }
const DAY_TYPES = [
  { value: 'WORKDAY', label: '平日' },
  { value: 'REST_DAY', label: '休息日' },
  { value: 'HOLIDAY', label: '國定假日/例假' },
]

const requests = ref([])
const form = ref({ date: '', start_time: '', end_time: '', hours: '', day_type: '', reason: '' })
const submitting = ref(false)
const error = ref('')

async function loadRequests() {
  const response = await apiClient.get('/api/overtime-requests/')
  requests.value = response.data.results
}

async function handleSubmit() {
  error.value = ''
  submitting.value = true
  try {
    await apiClient.post('/api/overtime-requests/', form.value)
    form.value = { date: '', start_time: '', end_time: '', hours: '', day_type: '', reason: '' }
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
          <input id="ot-start" v-model="form.start_time" type="time" required />
        </div>
        <div class="field" style="flex: 1">
          <label for="ot-end">結束時間</label>
          <input id="ot-end" v-model="form.end_time" type="time" required />
        </div>
      </div>
      <div class="field">
        <label for="ot-hours">時數</label>
        <input id="ot-hours" v-model="form.hours" type="number" step="0.5" min="0.5" required />
      </div>
      <div class="field">
        <label for="ot-day-type">日別</label>
        <select id="ot-day-type" v-model="form.day_type" required>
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
      <table v-if="requests.length">
        <thead>
          <tr>
            <th>日期</th>
            <th>時間</th>
            <th>時數</th>
            <th>日別</th>
            <th>費率倍數</th>
            <th>狀態</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="r in requests" :key="r.id">
            <td>{{ r.date }}</td>
            <td>{{ r.start_time }} ~ {{ r.end_time }}</td>
            <td>{{ r.hours }}</td>
            <td>{{ dayTypeLabel(r.day_type) }}</td>
            <td>{{ r.total_pay_multiplier ?? '—' }}</td>
            <td><span class="badge" :class="STATUS_BADGE[r.status]">{{ STATUS_LABELS[r.status] }}</span></td>
          </tr>
        </tbody>
      </table>
      <p v-else class="muted">尚無加班申請。</p>
    </div>
  </div>
</template>
