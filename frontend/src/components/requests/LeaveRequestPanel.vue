<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import apiClient from '../../api/client'

const STATUS_LABELS = { PENDING: '審核中', APPROVED: '已核准', REJECTED: '已駁回' }
const STATUS_BADGE = { PENDING: 'badge-pending', APPROVED: 'badge-approved', REJECTED: 'badge-rejected' }

const leaveTypes = ref([])
const requests = ref([])
const form = ref({ leave_type: '', start_date: '', end_date: '', reason: '' })
const previewDays = ref(null)
const previewError = ref('')
const submitting = ref(false)
const error = ref('')

const leaveTypeName = computed(() => (id) => leaveTypes.value.find((lt) => lt.id === id)?.name || '—')

async function loadLeaveTypes() {
  const response = await apiClient.get('/api/leave-types/')
  leaveTypes.value = response.data.results
}

async function loadRequests() {
  const response = await apiClient.get('/api/leave-requests/')
  requests.value = response.data.results
}

async function updatePreviewDays() {
  previewError.value = ''
  previewDays.value = null
  const { start_date, end_date } = form.value
  if (!start_date || !end_date) return
  if (end_date < start_date) {
    previewError.value = '結束日期不可早於起始日期。'
    return
  }
  try {
    const response = await apiClient.get('/api/leave-requests/calculate-days/', {
      params: { start_date, end_date },
    })
    previewDays.value = response.data.days
    if (previewDays.value <= 0) {
      previewError.value = '所選期間內沒有需請假的工作日（皆為例假、休息日或國定假日）。'
    }
  } catch {
    previewError.value = '天數試算失敗。'
  }
}

watch(() => [form.value.start_date, form.value.end_date], updatePreviewDays)

async function handleSubmit() {
  error.value = ''
  submitting.value = true
  try {
    const { leave_type, start_date, end_date, reason } = form.value
    await apiClient.post('/api/leave-requests/', { leave_type, start_date, end_date, reason })
    form.value = { leave_type: '', start_date: '', end_date: '', reason: '' }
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
        <select id="leave-type" v-model="form.leave_type" required>
          <option value="" disabled>請選擇假別</option>
          <option v-for="lt in leaveTypes" :key="lt.id" :value="lt.id">{{ lt.name }}</option>
        </select>
      </div>
      <div class="row">
        <div class="field" style="flex: 1">
          <label for="start-date">起始日期</label>
          <input id="start-date" v-model="form.start_date" type="date" required />
        </div>
        <div class="field" style="flex: 1">
          <label for="end-date">結束日期</label>
          <input id="end-date" v-model="form.end_date" type="date" required />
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
      <table v-if="requests.length">
        <thead>
          <tr>
            <th>假別</th>
            <th>期間</th>
            <th>天數</th>
            <th>狀態</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="r in requests" :key="r.id">
            <td>{{ leaveTypeName(r.leave_type) }}</td>
            <td>{{ r.start_date }} ~ {{ r.end_date }}</td>
            <td>{{ r.days }}</td>
            <td>
              <span class="badge" :class="STATUS_BADGE[r.status]">{{ STATUS_LABELS[r.status] }}</span>
              <p v-if="r.status === 'REJECTED' && r.rejection_reason" class="error-text reject-reason">
                駁回原因：{{ r.rejection_reason }}
              </p>
            </td>
          </tr>
        </tbody>
      </table>
      <p v-else class="muted">尚無請假申請。</p>
    </div>
  </div>
</template>

<style scoped>
.reject-reason {
  margin: 0.3em 0 0;
  font-size: 0.85rem;
}
</style>
