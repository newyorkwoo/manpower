<script setup>
import { computed, ref } from 'vue'
import apiClient from '../../../shared/api/client'
import ExportCsvButton from '../../../shared/components/ExportCsvButton.vue'
import { useApiError } from '../../../shared/composables/useApiError'

// 取代舊版 MonthlyAttendancePanel/OvertimePayrollPanel/LeaveBalancePanel 三個
// 幾乎複製貼上的元件（同樣的 query/loading/error/queried 狀態、同樣的查詢按鈕+
// CSV 匯出按鈕排版）。三份報表的差異只在：查詢端點、篩選欄位（年月 vs 基準日）、
// 表格欄位——全部改成 props 帶進來。
const props = defineProps({
  title: { type: String, required: true },
  description: { type: String, default: '' },
  endpoint: { type: String, required: true },
  columns: { type: Array, required: true }, // [{ key, label, format?: (value, row) => string }]
  filters: { type: Array, required: true }, // [{ key, label, type, inputProps?, default: () => value }]
  rowKey: { type: String, default: 'id' },
  exportFilenamePrefix: { type: String, required: true },
  emptyText: { type: String, default: '此區間內沒有可見的資料。' },
})

const filterValues = ref(Object.fromEntries(props.filters.map((f) => [f.key, f.default ? f.default() : ''])))
const rows = ref([])
const loading = ref(false)
const queried = ref(false)
const { error, setFromError, clear } = useApiError('查詢失敗，請確認查詢條件是否正確。')

async function query() {
  clear()
  loading.value = true
  try {
    const response = await apiClient.get(props.endpoint, { params: filterValues.value })
    rows.value = response.data.results
    queried.value = true
  } catch (err) {
    setFromError(err)
  } finally {
    loading.value = false
  }
}

const exportFilename = computed(
  () => `${props.exportFilenamePrefix}-${Object.values(filterValues.value).join('-')}.csv`,
)

function cellValue(column, row) {
  const value = row[column.key]
  return column.format ? column.format(value, row) : value
}
</script>

<template>
  <div class="card">
    <h3>{{ title }}</h3>
    <p v-if="description" class="muted">{{ description }}</p>
    <div class="row">
      <div v-for="f in filters" :key="f.key" class="field">
        <label :for="`filter-${f.key}`">{{ f.label }}</label>
        <input :id="`filter-${f.key}`" v-model="filterValues[f.key]" :type="f.type" v-bind="f.inputProps" />
      </div>
    </div>
    <div class="row">
      <button class="btn btn-primary" :disabled="loading" @click="query">查詢</button>
      <ExportCsvButton v-if="queried" :url="endpoint" :filename="exportFilename" :params="filterValues" />
    </div>

    <p v-if="error" class="error-text">{{ error }}</p>

    <table v-if="rows.length" style="margin-top: 1rem">
      <thead>
        <tr>
          <th v-for="col in columns" :key="col.key">{{ col.label }}</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="(row, idx) in rows" :key="row[rowKey] ?? idx">
          <td v-for="col in columns" :key="col.key">{{ cellValue(col, row) }}</td>
        </tr>
      </tbody>
    </table>
    <p v-else-if="queried" class="muted">{{ emptyText }}</p>
  </div>
</template>
