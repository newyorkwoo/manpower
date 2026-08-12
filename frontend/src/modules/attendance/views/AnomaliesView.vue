<script setup>
import { onMounted, ref } from 'vue'
import DataTable from '../../../shared/components/DataTable.vue'
import { useApiError } from '../../../shared/composables/useApiError'
import * as attendanceApi from '../api'
import { ANOMALY_LABELS } from '../constants'

const pending = ref([])
const reviewed = ref([])
const loading = ref(true)
const loadError = ref('')
const actingId = ref('')
const { error: actionError, setFromError } = useApiError('操作失敗，請稍後再試。')
const notes = ref({})

async function loadPending() {
  const response = await attendanceApi.fetchPunchRecords({ isAnomaly: true, isReviewed: false })
  pending.value = response.data.content
}

async function loadReviewed() {
  const response = await attendanceApi.fetchPunchRecords({ isAnomaly: true, isReviewed: true })
  reviewed.value = response.data.content.slice(0, 10)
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
    await attendanceApi.reviewPunchRecord(record.id, notes.value[record.id] || '')
    await loadAll()
  } catch (err) {
    setFromError(err)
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
            <strong>{{ record.employeeName }}</strong>
            <span class="muted">{{ record.locationName }}</span>
          </div>
          <p class="muted">
            {{ new Date(record.timestamp).toLocaleString('zh-TW') }} ·
            {{ record.punchType === 'CLOCK_IN' ? '上班' : '下班' }}
          </p>
          <ul class="reasons">
            <li v-for="reason in record.anomalyReasons" :key="reason">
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
      <DataTable
        :columns="[
          { key: 'employeeName', label: '員工' },
          { key: 'timestamp', label: '打卡時間' },
          { key: 'reviewedAt', label: '審閱時間' },
          { key: 'reviewedByEmployeeNo', label: '審閱人' },
          { key: 'reviewNote', label: '備註' },
        ]"
        :rows="reviewed"
        empty-text="尚無已審閱紀錄。"
      >
        <template #cell-timestamp="{ row }">{{ new Date(row.timestamp).toLocaleString('zh-TW') }}</template>
        <template #cell-reviewedAt="{ row }">{{ new Date(row.reviewedAt).toLocaleString('zh-TW') }}</template>
        <template #cell-reviewNote="{ row }">{{ row.reviewNote || '—' }}</template>
      </DataTable>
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
