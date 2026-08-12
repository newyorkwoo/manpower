<script setup>
import { onMounted, ref, watch } from 'vue'
import DataTable from '../../../shared/components/DataTable.vue'
import StatusBadge from '../../../shared/components/StatusBadge.vue'
import { REQUEST_STATUS_BADGE, REQUEST_STATUS_LABELS } from '../../../shared/constants/statusLabels'
import * as attendanceApi from '../api'

const ACTION_LABELS = { ADD: '新增缺漏打卡', MODIFY: '修正既有打卡時間' }

const locations = ref([])
const myPunchRecords = ref([])
const requests = ref([])
const form = ref({
  action: 'ADD',
  targetPunchRecordId: '',
  locationId: '',
  punchType: 'CLOCK_IN',
  correctedTimestamp: '',
  reason: '',
})
const submitting = ref(false)
const error = ref('')

watch(
  () => form.value.action,
  (action) => {
    if (action === 'ADD') {
      form.value.targetPunchRecordId = ''
    }
  },
)

async function loadLocations() {
  // /api/my-locations 回傳未分頁的純陣列。
  const response = await attendanceApi.fetchMyLocations()
  locations.value = response.data
}

async function loadMyPunchRecords() {
  const response = await attendanceApi.fetchPunchRecords()
  myPunchRecords.value = response.data.content
}

async function loadRequests() {
  const response = await attendanceApi.fetchPunchCorrections()
  requests.value = response.data.content
}

async function handleSubmit() {
  error.value = ''
  submitting.value = true
  try {
    const payload = { ...form.value }
    if (payload.action === 'ADD') {
      delete payload.targetPunchRecordId
    }
    await attendanceApi.createPunchCorrection(payload)
    form.value = {
      action: 'ADD',
      targetPunchRecordId: '',
      locationId: '',
      punchType: 'CLOCK_IN',
      correctedTimestamp: '',
      reason: '',
    }
    await loadRequests()
  } catch (err) {
    error.value = err.response?.data?.detail || '送出失敗，請確認欄位內容。'
  } finally {
    submitting.value = false
  }
}

function formatPunchRecord(record) {
  const time = new Date(record.timestamp).toLocaleString('zh-TW')
  return `${time} · ${record.punchType === 'CLOCK_IN' ? '上班' : '下班'}`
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
        <select id="corr-target" v-model="form.targetPunchRecordId" required>
          <option value="" disabled>請選擇打卡紀錄</option>
          <option v-for="record in myPunchRecords" :key="record.id" :value="record.id">
            {{ formatPunchRecord(record) }}
          </option>
        </select>
      </div>
      <div class="field">
        <label for="corr-location">地點</label>
        <select id="corr-location" v-model="form.locationId" required>
          <option value="" disabled>請選擇地點</option>
          <option v-for="loc in locations" :key="loc.id" :value="loc.id">{{ loc.name }}（{{ loc.code }}）</option>
        </select>
      </div>
      <div class="field">
        <label for="corr-punch-type">打卡類型</label>
        <select id="corr-punch-type" v-model="form.punchType" required>
          <option value="CLOCK_IN">上班</option>
          <option value="CLOCK_OUT">下班</option>
        </select>
      </div>
      <div class="field">
        <label for="corr-time">正確時間</label>
        <input id="corr-time" v-model="form.correctedTimestamp" type="datetime-local" required />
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
      <DataTable
        :columns="[
          { key: 'action', label: '類型' },
          { key: 'punchType', label: '打卡類型' },
          { key: 'correctedTimestamp', label: '正確時間' },
          { key: 'status', label: '狀態' },
        ]"
        :rows="requests"
        empty-text="尚無補打卡申請。"
      >
        <template #cell-action="{ value }">{{ ACTION_LABELS[value] }}</template>
        <template #cell-punchType="{ value }">{{ value === 'CLOCK_IN' ? '上班' : '下班' }}</template>
        <template #cell-correctedTimestamp="{ value }">{{ new Date(value).toLocaleString('zh-TW') }}</template>
        <template #cell-status="{ row }">
          <StatusBadge :status="row.status" :labels="REQUEST_STATUS_LABELS" :badge-classes="REQUEST_STATUS_BADGE" />
        </template>
      </DataTable>
    </div>
  </div>
</template>
