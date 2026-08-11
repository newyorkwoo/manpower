<script setup>
import { onMounted, ref } from 'vue'
import apiClient from '../api/client'

const ANOMALY_LABELS = {
  UNAUTHORIZED_LOCATION: '非授權打卡地點',
  OUT_OF_FENCE: '超出地理圍籬範圍',
  LOW_GPS_ACCURACY: 'GPS 精度不足',
  UNRECOGNIZED_DEVICE: '裝置未綁定（已達裝置數上限）',
  CLOCK_DRIFT: '裝置時間與伺服器時間差異過大',
  CROSS_LOCATION: '當日跨地點打卡',
}

const pending = ref([])
const reviewed = ref([])
const loading = ref(true)
const loadError = ref('')
const actingId = ref('')
const actionError = ref('')
const notes = ref({})

async function loadPending() {
  const response = await apiClient.get('/api/punch-records/?is_anomaly=true&is_reviewed=false')
  pending.value = response.data.results
}

async function loadReviewed() {
  const response = await apiClient.get('/api/punch-records/?is_anomaly=true&is_reviewed=true')
  reviewed.value = response.data.results.slice(0, 10)
}

async function loadAll() {
  loading.value = true
  loadError.value = ''
  try {
    await Promise.all([loadPending(), loadReviewed()])
  } catch {
    loadError.value = '無法載入異常打卡清單。'
  } finally {
    loading.value = false
  }
}

async function review(record) {
  actionError.value = ''
  actingId.value = record.id
  try {
    await apiClient.post(`/api/punch-records/${record.id}/review/`, {
      note: notes.value[record.id] || '',
    })
    await loadAll()
  } catch (err) {
    actionError.value = err.response?.data?.detail || '操作失敗，請稍後再試。'
  } finally {
    actingId.value = ''
  }
}

onMounted(loadAll)
</script>

<template>
  <div class="stack">
    <div class="card">
      <h2>待審閱異常打卡</h2>
      <p v-if="loading" class="muted">載入中…</p>
      <p v-else-if="loadError" class="error-text">{{ loadError }}</p>
      <p v-else-if="pending.length === 0" class="muted">目前沒有待審閱的異常打卡。</p>

      <div v-else class="stack">
        <div v-for="record in pending" :key="record.id" class="item card">
          <div class="item-header">
            <strong>{{ record.employee_display }}</strong>
            <span class="muted">{{ record.location_display }}</span>
          </div>
          <p class="muted">
            {{ new Date(record.timestamp).toLocaleString('zh-TW') }} ·
            {{ record.punch_type === 'CLOCK_IN' ? '上班' : '下班' }}
          </p>
          <ul class="reasons">
            <li v-for="reason in record.anomaly_reasons" :key="reason">
              {{ ANOMALY_LABELS[reason] || reason }}
            </li>
          </ul>
          <div class="field">
            <label :for="`note-${record.id}`">審閱備註</label>
            <input :id="`note-${record.id}`" v-model="notes[record.id]" type="text" placeholder="（選填）" />
          </div>
          <button class="btn btn-primary" :disabled="actingId === record.id" @click="review(record)">
            標記已審閱
          </button>
        </div>
      </div>
      <p v-if="actionError" class="error-text">{{ actionError }}</p>
    </div>

    <div class="card">
      <h2>近期已審閱紀錄</h2>
      <table v-if="reviewed.length">
        <thead>
          <tr>
            <th>員工</th>
            <th>打卡時間</th>
            <th>審閱時間</th>
            <th>審閱人</th>
            <th>備註</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="record in reviewed" :key="record.id">
            <td>{{ record.employee_display }}</td>
            <td>{{ new Date(record.timestamp).toLocaleString('zh-TW') }}</td>
            <td>{{ new Date(record.reviewed_at).toLocaleString('zh-TW') }}</td>
            <td>{{ record.reviewed_by_display }}</td>
            <td>{{ record.review_note || '—' }}</td>
          </tr>
        </tbody>
      </table>
      <p v-else class="muted">尚無已審閱紀錄。</p>
    </div>
  </div>
</template>

<style scoped>
.item {
  box-shadow: none;
  border: 1px solid var(--border);
  padding: 1rem;
  text-align: left;
}

.item-header {
  display: flex;
  justify-content: space-between;
  margin-bottom: 0.3rem;
}

.reasons {
  margin: 0.4em 0 0.8em;
  padding-left: 1.2em;
  color: var(--warning);
  font-size: 0.9rem;
}
</style>
