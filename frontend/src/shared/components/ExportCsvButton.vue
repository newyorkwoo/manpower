<script setup>
import { ref } from 'vue'
import { downloadCsv } from '../api/download'
import { extractApiErrorMessage } from '../composables/useApiError'

const props = defineProps({
  url: { type: String, required: true },
  filename: { type: String, required: true },
  params: { type: Object, default: () => ({}) },
  label: { type: String, default: '匯出 CSV' },
})

const exporting = ref(false)
const error = ref('')

async function handleExport() {
  error.value = ''
  exporting.value = true
  try {
    // params 以物件傳入交給 axios 組成 querystring，取代舊版三個報表面板
    // 各自手動在 URL 字串後面接 `&export=csv` 的作法。
    await downloadCsv(props.url, props.filename, { ...props.params, export: 'csv' })
  } catch (err) {
    error.value = extractApiErrorMessage(err, '匯出失敗，請稍後再試。')
  } finally {
    exporting.value = false
  }
}
</script>

<template>
  <div class="export-csv-button">
    <button class="btn btn-secondary" type="button" :disabled="exporting" @click="handleExport">
      {{ exporting ? '匯出中…' : label }}
    </button>
    <p v-if="error" class="error-text">{{ error }}</p>
  </div>
</template>
