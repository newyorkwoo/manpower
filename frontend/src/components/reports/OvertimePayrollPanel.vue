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
    const response = await apiClient.get('/api/reports/overtime-payroll/', {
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
    `/api/reports/overtime-payroll/?year=${year.value}&month=${month.value}&export=csv`,
    `overtime-payroll-${year.value}-${String(month.value).padStart(2, '0')}.csv`,
  )
}
</script>

<template>
  <div class="card">
    <h3>加班費對接報表</h3>
    <p class="muted">僅列出已核准的加班申請，費率倍數依勞基法最低標準送出當下計算存檔。</p>
    <div class="row">
      <div class="field">
        <label for="ot-year">年</label>
        <input id="ot-year" v-model.number="year" type="number" />
      </div>
      <div class="field">
        <label for="ot-month">月</label>
        <input id="ot-month" v-model.number="month" type="number" min="1" max="12" />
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
          <th>日期</th>
          <th>時間</th>
          <th>時數</th>
          <th>日別</th>
          <th>費率倍數</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="(r, idx) in rows" :key="idx">
          <td>{{ r.employee_no }}</td>
          <td>{{ r.name }}</td>
          <td>{{ r.date }}</td>
          <td>{{ r.start_time }} ~ {{ r.end_time }}</td>
          <td>{{ r.hours }}</td>
          <td>{{ r.day_type }}</td>
          <td>{{ r.total_pay_multiplier }}</td>
        </tr>
      </tbody>
    </table>
    <p v-else-if="queried" class="muted">此區間內沒有已核准的加班申請。</p>
  </div>
</template>
