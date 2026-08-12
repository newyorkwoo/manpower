<script setup>
import { computed, onMounted, ref } from 'vue'
import DataTable from '../../../shared/components/DataTable.vue'
import { useApiError } from '../../../shared/composables/useApiError'
import * as approvalsApi from '../api'

const TARGET_TYPE_LABELS = {
  LEAVE_REQUEST: '請假申請',
  OVERTIME_REQUEST: '加班申請',
  PUNCH_CORRECTION_REQUEST: '補打卡申請',
}

const steps = ref([])
const loading = ref(true)
const loadError = ref('')
const actingStepId = ref('')
const { error: actionError, setFromError } = useApiError('操作失敗，請稍後再試。')
const comments = ref({})

const pendingSteps = computed(() => steps.value.filter((s) => s.status === 'PENDING'))
const historySteps = computed(() => steps.value.filter((s) => s.status !== 'PENDING'))

async function loadSteps() {
  loading.value = true
  loadError.value = ''
  try {
    const response = await approvalsApi.fetchApprovalSteps()
    steps.value = response.data
  } catch {
    loadError.value = '無法載入簽核佇列。'
  } finally {
    loading.value = false
  }
}

async function act(step, action) {
  actionError.value = ''
  actingStepId.value = step.id
  try {
    await approvalsApi.actOnApprovalStep(step.id, action, comments.value[step.id] || '')
    await loadSteps()
  } catch (err) {
    setFromError(err)
  } finally {
    actingStepId.value = ''
  }
}

onMounted(loadSteps)
</script>

<template>
  <div class="stack">
    <div class="card">
      <h2>待簽核項目</h2>
      <p v-if="loading" class="muted">載入中…</p>
      <p v-else-if="loadError" class="error-text">{{ loadError }}</p>
      <p v-else-if="pendingSteps.length === 0" class="muted">目前沒有待簽核項目。</p>

      <div v-else class="stack">
        <div v-for="step in pendingSteps" :key="step.id" class="step card">
          <div class="step-header">
            <span class="badge badge-pending">{{ TARGET_TYPE_LABELS[step.targetType] || step.targetType }}</span>
            <span class="muted">第 {{ step.stepOrder }} 關</span>
          </div>
          <p class="summary">{{ step.targetSummary }}</p>
          <div class="field">
            <label :for="`comment-${step.id}`">簽核意見</label>
            <input :id="`comment-${step.id}`" v-model="comments[step.id]" type="text" placeholder="（選填）" />
          </div>
          <div class="row">
            <button
              class="btn btn-primary"
              :disabled="actingStepId === step.id"
              @click="act(step, 'approve')"
            >
              核准
            </button>
            <button
              class="btn btn-danger"
              :disabled="actingStepId === step.id"
              @click="act(step, 'reject')"
            >
              駁回
            </button>
          </div>
        </div>
      </div>
      <p v-if="actionError" class="error-text">{{ actionError }}</p>
    </div>

    <div class="card">
      <h2>已處理紀錄</h2>
      <DataTable
        :columns="[
          { key: 'targetType', label: '類型' },
          { key: 'targetSummary', label: '內容' },
          { key: 'status', label: '狀態' },
          { key: 'actedAt', label: '處理時間' },
        ]"
        :rows="historySteps"
        empty-text="尚無已處理紀錄。"
      >
        <template #cell-targetType="{ value }">{{ TARGET_TYPE_LABELS[value] || value }}</template>
        <template #cell-status="{ value }">
          <span class="badge" :class="value === 'APPROVED' ? 'badge-approved' : 'badge-rejected'">
            {{ value === 'APPROVED' ? '已核准' : '已駁回' }}
          </span>
        </template>
        <template #cell-actedAt="{ value }">{{ value ? new Date(value).toLocaleString('zh-TW') : '—' }}</template>
      </DataTable>
    </div>
  </div>
</template>

<style scoped>
.step {
  box-shadow: none;
  border: 1px solid var(--border);
  padding: 1rem;
}

.step-header {
  display: flex;
  align-items: center;
  gap: 0.6rem;
  margin-bottom: 0.5rem;
}

.summary {
  font-weight: 600;
  margin-bottom: 0.8rem;
}
</style>
