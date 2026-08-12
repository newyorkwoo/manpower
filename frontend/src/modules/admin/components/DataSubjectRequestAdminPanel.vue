<script setup>
import { onMounted, ref } from 'vue'
import StatusBadge from '../../../shared/components/StatusBadge.vue'
import { useApiError } from '../../../shared/composables/useApiError'
import { DATA_SUBJECT_REQUEST_STATUS_BADGE, DATA_SUBJECT_REQUEST_STATUS_LABELS } from '../../../shared/constants/statusLabels'
import * as adminApi from '../api'

const REQUEST_TYPE_LABELS = {
  ACCESS: '查詢／閱覽',
  COPY: '複製',
  CORRECTION: '補充／更正',
  STOP_PROCESSING: '停止蒐集／處理／利用',
  DELETION: '刪除',
}

const RESOLUTION_STATUSES = ['IN_PROGRESS', 'RESOLVED', 'REJECTED']

const requests = ref([])
const loading = ref(true)
const loadError = ref('')
const actingId = ref('')
const { error: actionError, setFromError } = useApiError('操作失敗，請稍後再試。')
const forms = ref({})

function formFor(id) {
  if (!forms.value[id]) {
    forms.value[id] = { status: 'IN_PROGRESS', resolutionNote: '' }
  }
  return forms.value[id]
}

async function loadRequests() {
  loading.value = true
  loadError.value = ''
  try {
    const response = await adminApi.fetchAdminDataSubjectRequests({ size: 50 })
    requests.value = response.data.content
  } catch {
    loadError.value = '無法載入個資權利請求清單。'
  } finally {
    loading.value = false
  }
}

async function resolve(request) {
  actionError.value = ''
  actingId.value = request.id
  try {
    const form = formFor(request.id)
    await adminApi.resolveDataSubjectRequest(request.id, form)
    await loadRequests()
  } catch (err) {
    setFromError(err)
  } finally {
    actingId.value = ''
  }
}

onMounted(loadRequests)
</script>

<template>
  <div class="card">
    <h3>個資權利請求</h3>
    <p v-if="loading" class="muted">載入中…</p>
    <p v-else-if="loadError" class="error-text">{{ loadError }}</p>
    <p v-else-if="requests.length === 0" class="muted">目前沒有個資權利請求。</p>

    <div v-else class="stack">
      <div v-for="request in requests" :key="request.id" class="item card">
        <div class="item-header">
          <span class="badge badge-pending">{{ REQUEST_TYPE_LABELS[request.requestType] || request.requestType }}</span>
          <StatusBadge :status="request.status" :labels="DATA_SUBJECT_REQUEST_STATUS_LABELS" :badge-classes="DATA_SUBJECT_REQUEST_STATUS_BADGE" />
        </div>
        <p class="muted">{{ new Date(request.createdAt).toLocaleString('zh-TW') }}</p>
        <p v-if="request.detail">{{ request.detail }}</p>

        <template v-if="request.status === 'PENDING' || request.status === 'IN_PROGRESS'">
          <div class="row">
            <div class="field" style="flex: 1">
              <label :for="`status-${request.id}`">處理狀態</label>
              <select :id="`status-${request.id}`" v-model="formFor(request.id).status">
                <option v-for="s in RESOLUTION_STATUSES" :key="s" :value="s">{{ DATA_SUBJECT_REQUEST_STATUS_LABELS[s] }}</option>
              </select>
            </div>
          </div>
          <div class="field">
            <label :for="`note-${request.id}`">處理結果說明</label>
            <input :id="`note-${request.id}`" v-model="formFor(request.id).resolutionNote" type="text" />
          </div>
          <button class="btn btn-primary" :disabled="actingId === request.id" @click="resolve(request)">
            更新處理結果
          </button>
        </template>
        <p v-else-if="request.resolutionNote" class="muted">處理結果：{{ request.resolutionNote }}</p>
      </div>
    </div>
    <p v-if="actionError" class="error-text">{{ actionError }}</p>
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
  align-items: center;
  gap: 0.6rem;
  margin-bottom: 0.3rem;
}
</style>
