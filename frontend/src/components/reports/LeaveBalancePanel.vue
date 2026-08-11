<script setup>
import { ref } from 'vue'
import apiClient from '../../api/client'
import { downloadCsv } from '../../api/download'

function today() {
  return new Date().toISOString().slice(0, 10)
}

const asOf = ref(today())
const rows = ref([])
const loading = ref(false)
const error = ref('')
const queried = ref(false)

async function query() {
  error.value = ''
  loading.value = true
  try {
    const response = await apiClient.get('/api/reports/leave-balances/', {
      params: { as_of: asOf.value },
    })
    rows.value = response.data.results
    queried.value = true
  } catch {
    error.value = '查詢失敗，請稍後再試。'
  } finally {
    loading.value = false
  }
}

function exportCsv() {
  downloadCsv(`/api/reports/leave-balances/?as_of=${asOf.value}&export=csv`, `leave-balances-${asOf.value}.csv`)
}
</script>

<template>
  <div class="card">
    <h3>特休（及各假別）餘額報表</h3>
    <div class="field">
      <label for="lb-as-of">查詢基準日</label>
      <input id="lb-as-of" v-model="asOf" type="date" />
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
          <th>假別</th>
          <th>期間</th>
          <th>核發天數</th>
          <th>已用天數</th>
          <th>剩餘天數</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="(r, idx) in rows" :key="idx">
          <td>{{ r.employee_no }}</td>
          <td>{{ r.name }}</td>
          <td>{{ r.leave_type }}</td>
          <td>{{ r.period_start }} ~ {{ r.period_end }}</td>
          <td>{{ r.granted_days }}</td>
          <td>{{ r.used_days }}</td>
          <td>{{ r.remaining_days }}</td>
        </tr>
      </tbody>
    </table>
    <p v-else-if="queried" class="muted">查無資料。</p>
  </div>
</template>
