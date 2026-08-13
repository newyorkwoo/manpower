<script setup>
import { onMounted, ref } from 'vue'
import DataTable from '../../../shared/components/DataTable.vue'
import * as adminApi from '../api'

const logs = ref([])
const loading = ref(true)
const loadError = ref('')

async function loadLogs() {
  loading.value = true
  loadError.value = ''
  try {
    const response = await adminApi.fetchAuditLogs({ size: 50 })
    logs.value = response.data.content
  } catch {
    loadError.value = '無法載入稽核紀錄。'
  } finally {
    loading.value = false
  }
}

onMounted(loadLogs)
</script>

<template>
  <div class="card">
    <h3>稽核紀錄</h3>
    <p v-if="loading" class="muted">載入中…</p>
    <p v-else-if="loadError" class="error-text">{{ loadError }}</p>
    <DataTable
      v-else
      :columns="[
        { key: 'timestamp', label: '時間' },
        { key: 'actorName', label: '修改人' },
        { key: 'actionType', label: '動作' },
        { key: 'targetType', label: '對象類型' },
        { key: 'reason', label: '原因' },
      ]"
      :rows="logs"
      empty-text="尚無稽核紀錄。"
    >
      <template #cell-timestamp="{ value }">{{ new Date(value).toLocaleString('zh-TW') }}</template>
      <template #cell-actorName="{ value }">{{ value || '—' }}</template>
      <template #cell-reason="{ value }">{{ value || '—' }}</template>
    </DataTable>
  </div>
</template>
