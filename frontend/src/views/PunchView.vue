<script setup>
import { Geolocation } from '@capacitor/geolocation'
import { onMounted, ref } from 'vue'
import apiClient from '../api/client'
import { getDeviceId } from '../native/device'

const ANOMALY_LABELS = {
  UNAUTHORIZED_LOCATION: '非授權打卡地點',
  OUT_OF_FENCE: '超出地理圍籬範圍',
  LOW_GPS_ACCURACY: 'GPS 精度不足',
  UNRECOGNIZED_DEVICE: '裝置未綁定（已達裝置數上限）',
  CLOCK_DRIFT: '裝置時間與伺服器時間差異過大',
  CROSS_LOCATION: '當日跨地點打卡',
}

const locations = ref([])
const locationsError = ref('')
const selectedLocationId = ref('')
const submitting = ref(false)
const submitError = ref('')
const lastResult = ref(null)
const recentPunches = ref([])

async function loadLocations() {
  try {
    const response = await apiClient.get('/api/my-locations/')
    locations.value = response.data.results
    if (locations.value.length === 1) {
      selectedLocationId.value = locations.value[0].id
    }
  } catch {
    locationsError.value = '無法載入您的授權打卡地點，請聯絡系統管理者確認權限設定。'
  }
}

async function loadRecentPunches() {
  try {
    const response = await apiClient.get('/api/punch-records/')
    recentPunches.value = response.data.results.slice(0, 5)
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
    const [position, deviceId] = await Promise.all([
      Geolocation.getCurrentPosition({ enableHighAccuracy: true, timeout: 10000 }),
      getDeviceId(),
    ])
    const response = await apiClient.post('/api/punch/', {
      location: selectedLocationId.value,
      punch_type: punchType,
      point: {
        type: 'Point',
        coordinates: [position.coords.longitude, position.coords.latitude],
      },
      accuracy_meters: position.coords.accuracy,
      device_id: deviceId,
      device_timestamp: new Date().toISOString(),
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
        <span v-if="!lastResult.is_anomaly" class="badge badge-approved">打卡成功</span>
        <span v-else class="badge badge-anomaly">打卡成功，但有異常標記</span>
        <ul v-if="lastResult.anomaly_reasons?.length" class="reasons">
          <li v-for="reason in lastResult.anomaly_reasons" :key="reason">
            {{ ANOMALY_LABELS[reason] || reason }}
          </li>
        </ul>
      </div>
    </div>

    <div class="card">
      <h2>最近打卡紀錄</h2>
      <table v-if="recentPunches.length">
        <thead>
          <tr>
            <th>時間</th>
            <th>類型</th>
            <th>狀態</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="record in recentPunches" :key="record.id">
            <td>{{ new Date(record.timestamp).toLocaleString('zh-TW') }}</td>
            <td>{{ record.punch_type === 'CLOCK_IN' ? '上班' : '下班' }}</td>
            <td>
              <span v-if="record.is_anomaly" class="badge badge-anomaly">異常</span>
              <span v-else class="badge badge-approved">正常</span>
            </td>
          </tr>
        </tbody>
      </table>
      <p v-else class="muted">尚無打卡紀錄。</p>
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
