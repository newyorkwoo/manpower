<script setup>
import { onMounted, ref, watch } from 'vue'
import apiClient from '../../api/client'

const STATUS_LABELS = { PENDING: '審核中', APPROVED: '已核准', REJECTED: '已駁回' }
const STATUS_BADGE = { PENDING: 'badge-pending', APPROVED: 'badge-approved', REJECTED: 'badge-rejected' }
const ACTION_LABELS = { ADD: '新增缺漏打卡', MODIFY: '修正既有打卡時間' }

const locations = ref([])
const myPunchRecords = ref([])
const requests = ref([])
const form = ref({
  action: 'ADD',
  target_punch_record: '',
  location: '',
  punch_type: 'CLOCK_IN',
  corrected_timestamp: '',
  reason: '',
})
const submitting = ref(false)
const error = ref('')

watch(
  () => form.value.action,
  (action) => {
    if (action === 'ADD') {
      form.value.target_punch_record = ''
    }
  },
)

async function loadLocations() {
  const response = await apiClient.get('/api/my-locations/')
  locations.value = response.data.results
}

async function loadMyPunchRecords() {
  const response = await apiClient.get('/api/punch-records/')
  myPunchRecords.value = response.data.results
}

async function loadRequests() {
  const response = await apiClient.get('/api/punch-corrections/')
  requests.value = response.data.results
}

async function handleSubmit() {
  error.value = ''
  submitting.value = true
  try {
    const payload = { ...form.value }
    if (payload.action === 'ADD') {
      delete payload.target_punch_record
    }
    await apiClient.post('/api/punch-corrections/', payload)
    form.value = {
      action: 'ADD',
      target_punch_record: '',
      location: '',
      punch_type: 'CLOCK_IN',
      corrected_timestamp: '',
      reason: '',
    }
    await loadRequests()
  } catch (err) {
    const data = err.response?.data
    error.value = data?.detail || data?.target_punch_record?.[0] || data?.reason?.[0] || '送出失敗，請確認欄位內容。'
  } finally {
    submitting.value = false
  }
}

function formatPunchRecord(record) {
  const time = new Date(record.timestamp).toLocaleString('zh-TW')
  return `${time} · ${record.punch_type === 'CLOCK_IN' ? '上班' : '下班'}`
}

onMounted(() => {
  loadLocations()
  loadMyPunchRecords()
  loadRequests()
})
</script>

<template>
  <div class="stack">
    <form class="card" @submit.prevent="handleSubmit">
      <h3>補打卡申請</h3>
      <div class="field">
        <label for="corr-action">類型</label>
        <select id="corr-action" v-model="form.action" required>
          <option value="ADD">新增缺漏打卡</option>
          <option value="MODIFY">修正既有打卡時間</option>
        </select>
      </div>
      <div v-if="form.action === 'MODIFY'" class="field">
        <label for="corr-target">要修正的打卡紀錄</label>
        <select id="corr-target" v-model="form.target_punch_record" required>
          <option value="" disabled>請選擇打卡紀錄</option>
          <option v-for="record in myPunchRecords" :key="record.id" :value="record.id">
            {{ formatPunchRecord(record) }}
          </option>
        </select>
      </div>
      <div class="field">
        <label for="corr-location">地點</label>
        <select id="corr-location" v-model="form.location" required>
          <option value="" disabled>請選擇地點</option>
          <option v-for="loc in locations" :key="loc.id" :value="loc.id">{{ loc.name }}（{{ loc.code }}）</option>
        </select>
      </div>
      <div class="field">
        <label for="corr-punch-type">打卡類型</label>
        <select id="corr-punch-type" v-model="form.punch_type" required>
          <option value="CLOCK_IN">上班</option>
          <option value="CLOCK_OUT">下班</option>
        </select>
      </div>
      <div class="field">
        <label for="corr-time">正確時間</label>
        <input id="corr-time" v-model="form.corrected_timestamp" type="datetime-local" required />
      </div>
      <div class="field">
        <label for="corr-reason">原因（必填）</label>
        <textarea id="corr-reason" v-model="form.reason" required></textarea>
      </div>
      <p v-if="error" class="error-text">{{ error }}</p>
      <button class="btn btn-primary" type="submit" :disabled="submitting">送出申請</button>
    </form>

    <div class="card">
      <h3>我的補打卡申請</h3>
      <table v-if="requests.length">
        <thead>
          <tr>
            <th>類型</th>
            <th>打卡類型</th>
            <th>正確時間</th>
            <th>狀態</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="r in requests" :key="r.id">
            <td>{{ ACTION_LABELS[r.action] }}</td>
            <td>{{ r.punch_type === 'CLOCK_IN' ? '上班' : '下班' }}</td>
            <td>{{ new Date(r.corrected_timestamp).toLocaleString('zh-TW') }}</td>
            <td><span class="badge" :class="STATUS_BADGE[r.status]">{{ STATUS_LABELS[r.status] }}</span></td>
          </tr>
        </tbody>
      </table>
      <p v-else class="muted">尚無補打卡申請。</p>
    </div>
  </div>
</template>
