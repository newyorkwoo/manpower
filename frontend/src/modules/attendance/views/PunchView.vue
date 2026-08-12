<script setup>
import { onMounted, ref } from 'vue'
import { getDeviceId } from '../../../native/device'
import { getCurrentPosition } from '../../../native/geolocation'
import DataTable from '../../../shared/components/DataTable.vue'
import * as attendanceApi from '../api'
import { ANOMALY_LABELS } from '../constants'

const locations = ref([])
const locationsError = ref('')
const selectedLocationId = ref('')
const submitting = ref(false)
const submitError = ref('')
const lastResult = ref(null)
const recentPunches = ref([])

async function loadLocations() {
  try {
    // /api/my-locations 回傳未分頁的純陣列，不是 { results: [...] }。
    const response = await attendanceApi.fetchMyLocations()
    locations.value = response.data
    if (locations.value.length === 1) {
      selectedLocationId.value = locations.value[0].id
    }
  } catch {
    locationsError.value = '無法載入您的授權打卡地點，請聯絡系統管理者確認權限設定。'
  }
}

async function loadRecentPunches() {
  try {
    // /api/punch-records 是 Spring Data Page，內容在 .content，不是 .results。
    const response = await attendanceApi.fetchPunchRecords()
    recentPunches.value = response.data.content.slice(0, 5)
  } catch {
    // 最近紀錄僅供參考，載入失敗不影響打卡功能
  }
}

async function submitPunch(punchType) {
  submitError.value = ''
  lastResult.value = null

  if (!selectedLocationId.value) {
    submitError.value = '請先選擇打卡地點。'
    return
  }

  submitting.value = true
  try {
    const [position, deviceId] = await Promise.all([getCurrentPosition(), getDeviceId()])
    const response = await attendanceApi.submitPunch({
      locationId: selectedLocationId.value,
      punchType,
      point: {
        type: 'Point',
        coordinates: [position.coords.longitude, position.coords.latitude],
      },
      accuracyMeters: position.coords.accuracy,
      deviceId,
      deviceTimestamp: new Date().toISOString(),
    })
    lastResult.value = response.data
    loadRecentPunches()
  } catch (err) {
    if (err.response?.data?.detail) {
      submitError.value = err.response.data.detail
    } else if (err.code === 1 || /denied/i.test(err.message || '')) {
      submitError.value = '無法取得定位權限，請允許 App 存取您的位置後再試一次。'
    } else {
      submitError.value = '打卡失敗，請稍後再試。'
    }
  } finally {
    submitting.value = false
  }
}

onMounted(() => {
  loadLocations()
  loadRecentPunches()
})
</script>

<template>
  <div class="stack">
    <div class="card">
      <h2>打卡</h2>

      <p v-if="locationsError" class="error-text">{{ locationsError }}</p>
      <p v-else-if="locations.length === 0" class="muted">目前沒有任何有效的打卡地點授權，請聯絡管理者。</p>

      <div v-else class="field">
        <label for="location">打卡地點</label>
        <select id="location" v-model="selectedLocationId">
          <option value="" disabled>請選擇地點</option>
          <option v-for="loc in locations" :key="loc.id" :value="loc.id">{{ loc.name }}（{{ loc.code }}）</option>
        </select>
      </div>

      <div class="row">
        <button class="btn btn-primary" :disabled="submitting" @click="submitPunch('CLOCK_IN')">上班打卡</button>
        <button class="btn btn-secondary" :disabled="submitting" @click="submitPunch('CLOCK_OUT')">下班打卡</button>
      </div>

      <p v-if="submitting" class="muted">定位並送出中…</p>
      <p v-if="submitError" class="error-text">{{ submitError }}</p>

      <div v-if="lastResult" class="result">
        <span v-if="!lastResult.anomaly" class="badge badge-approved">打卡成功</span>
        <span v-else class="badge badge-anomaly">打卡成功，但有異常標記</span>
        <ul v-if="lastResult.anomalyReasons?.length" class="reasons">
          <li v-for="reason in lastResult.anomalyReasons" :key="reason">
            {{ ANOMALY_LABELS[reason] || reason }}
          </li>
        </ul>
      </div>
    </div>

    <div class="card">
      <h2>最近打卡紀錄</h2>
      <DataTable
        :columns="[{ key: 'timestamp', label: '時間' }, { key: 'punchType', label: '類型' }, { key: 'status', label: '狀態' }]"
        :rows="recentPunches"
        empty-text="尚無打卡紀錄。"
      >
        <template #cell-timestamp="{ row }">{{ new Date(row.timestamp).toLocaleString('zh-TW') }}</template>
        <template #cell-punchType="{ row }">{{ row.punchType === 'CLOCK_IN' ? '上班' : '下班' }}</template>
        <template #cell-status="{ row }">
          <span v-if="row.anomaly" class="badge badge-anomaly">異常</span>
          <span v-else class="badge badge-approved">正常</span>
        </template>
      </DataTable>
    </div>
  </div>
</template>

<style scoped>
.result {
  margin-top: 1rem;
}

.reasons {
  margin: 0.6em 0 0;
  padding-left: 1.2em;
  color: var(--text-muted);
  font-size: 0.9rem;
}
</style>
