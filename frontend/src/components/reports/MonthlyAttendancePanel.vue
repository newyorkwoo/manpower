<script setup>
import { ref } from 'vue'
import apiClient from '../../api/client'
import { downloadCsv } from '../../api/download'

const now = new Date()
const year = ref(now.getFullYear())
const month = ref(now.getMonth() + 1)
const rows = ref([])
const loading = ref(false)
const error = ref('')
const queried = ref(false)

async function query() {
  error.value = ''
  loading.value = true
  try {
    const response = await apiClient.get('/api/reports/monthly-attendance/', {
      params: { year: year.value, month: month.value },
    })
    rows.value = response.data.results
    queried.value = true
  } catch {
    error.value = '查詢失敗，請確認年月是否正確。'
  } finally {
    loading.value = false
  }
}

function exportCsv() {
  downloadCsv(
    `/api/reports/monthly-attendance/?year=${year.value}&month=${month.value}&export=csv`,
    `monthly-attendance-${year.value}-${String(month.value).padStart(2, '0')}.csv`,
  )
}
</script>

<template>
  <div class="card">
    <h3>出勤月報表</h3>
    <div class="row">
      <div class="field">
        <label for="ma-year">年</label>
        <input id="ma-year" v-model.number="year" type="number" />
      </div>
      <div class="field">
        <label for="ma-month">月</label>
        <input id="ma-month" v-model.number="month" type="number" min="1" max="12" />
      </div>
    </div>
    <div class="row">
      <button class="btn btn-primary" :disabled="loading" @click="query">查詢</button>
      <button class="btn btn-secondary" :disabled="!queried" @click="exportCsv">匯出 CSV</button>
    </div>

    <p v-if="error" class="error-text">{{ error }}</p>

    <table v-if="rows.length" style="margin-top: 1rem">
      <thead>
        <tr>
          <th>員工編號</th>
          <th>姓名</th>
          <th>部門</th>
          <th>出勤天數</th>
          <th>異常次數</th>
          <th>加班時數</th>
          <th>請假天數</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="r in rows" :key="r.employee_id">
          <td>{{ r.employee_no }}</td>
          <td>{{ r.name }}</td>
          <td>{{ r.department }}</td>
          <td>{{ r.work_days }}</td>
          <td>{{ r.anomaly_count }}</td>
          <td>{{ r.overtime_hours }}</td>
          <td>{{ r.leave_days }}</td>
        </tr>
      </tbody>
    </table>
    <p v-else-if="queried" class="muted">此區間內沒有可見的員工資料。</p>
  </div>
</template>
