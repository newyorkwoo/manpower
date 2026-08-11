<script setup>
import { computed, onMounted, ref } from 'vue'
import apiClient from '../../api/client'
import { downloadJson } from '../../api/download'
import { useAuthStore } from '../../stores/auth'

const REQUEST_TYPE_LABELS = {
  ACCESS: '查詢／閱覽',
  COPY: '複製',
  CORRECTION: '補充／更正',
  STOP_PROCESSING: '停止蒐集／處理／利用',
  DELETION: '刪除',
}
const STATUS_LABELS = { PENDING: '受理中', IN_PROGRESS: '處理中', RESOLVED: '已完成', REJECTED: '無法受理' }
const STATUS_BADGE = {
  PENDING: 'badge-pending',
  IN_PROGRESS: 'badge-pending',
  RESOLVED: 'badge-approved',
  REJECTED: 'badge-rejected',
}

const auth = useAuthStore()
const requests = ref([])
const form = ref({ request_type: '', detail: '' })
const submitting = ref(false)
const error = ref('')
const exporting = ref(false)
const exportError = ref('')

const requestTypeName = computed(() => (type) => REQUEST_TYPE_LABELS[type] || type)

async function loadRequests() {
  const response = await apiClient.get('/api/data-subject-requests/')
  requests.value = response.data.results
}

async function handleExport() {
  exportError.value = ''
  exporting.value = true
  try {
    const response = await apiClient.get('/api/my-data/export/')
    const filename = `my-data-${auth.me?.employee_no || 'export'}-${new Date().toISOString().slice(0, 10)}.json`
    downloadJson(response.data, filename)
  } catch {
    exportError.value = '匯出失敗，請稍後再試。'
  } finally {
    exporting.value = false
  }
}

async function handleSubmit() {
  error.value = ''
  submitting.value = true
  try {
    await apiClient.post('/api/data-subject-requests/', form.value)
    form.value = { request_type: '', detail: '' }
    await loadRequests()
  } catch (err) {
    error.value = err.response?.data?.detail || '送出失敗，請確認欄位內容。'
  } finally {
    submitting.value = false
  }
}

onMounted(loadRequests)
</script>

<template>
  <div class="stack">
    <div class="card">
      <h3>下載我的資料</h3>
      <p class="muted">依個資法第 3、11 條，您可以查詢／閱覽並取得您在本系統中留存的個人資料複本。</p>
      <button class="btn btn-secondary" type="button" :disabled="exporting" @click="handleExport">
        {{ exporting ? '匯出中…' : '下載我的資料（JSON）' }}
      </button>
      <p v-if="exportError" class="error-text">{{ exportError }}</p>
    </div>

    <form class="card" @submit.prevent="handleSubmit">
      <h3>提出個資權利請求</h3>
      <p class="muted">補充／更正、停止蒐集處理利用或刪除等請求，將由系統管理者受理並回覆處理結果。</p>
      <div class="field">
        <label for="request-type">請求類型</label>
        <select id="request-type" v-model="form.request_type" required>
          <option value="" disabled>請選擇請求類型</option>
          <option v-for="(label, key) in REQUEST_TYPE_LABELS" :key="key" :value="key">{{ label }}</option>
        </select>
      </div>
      <div class="field">
        <label for="detail">說明</label>
        <textarea id="detail" v-model="form.detail" placeholder="請描述您希望查詢、更正或刪除的內容"></textarea>
      </div>
      <p v-if="error" class="error-text">{{ error }}</p>
      <button class="btn btn-primary" type="submit" :disabled="submitting">送出請求</button>
    </form>

    <div class="card">
      <h3>我的請求紀錄</h3>
      <table v-if="requests.length">
        <thead>
          <tr>
            <th>類型</th>
            <th>送出時間</th>
            <th>狀態</th>
            <th>處理結果</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="r in requests" :key="r.id">
            <td>{{ requestTypeName(r.request_type) }}</td>
            <td>{{ new Date(r.created_at).toLocaleString('zh-TW') }}</td>
            <td><span class="badge" :class="STATUS_BADGE[r.status]">{{ STATUS_LABELS[r.status] }}</span></td>
            <td>{{ r.resolution_note || '—' }}</td>
          </tr>
        </tbody>
      </table>
      <p v-else class="muted">尚無請求紀錄。</p>
    </div>
  </div>
</template>
