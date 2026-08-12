<script setup>
import { onMounted, ref } from 'vue'
import DataTable from '../../../shared/components/DataTable.vue'
import { useApiError } from '../../../shared/composables/useApiError'
import * as adminApi from '../api'

const legalEntities = ref([])
const holidays = ref([])
const form = ref({ legalEntityId: '', date: '', name: '' })
const submitting = ref(false)
const { error, setFromError, clear } = useApiError('新增失敗，請確認欄位內容。')

const legalEntityName = (id) => legalEntities.value.find((le) => le.id === id)?.name || '—'

async function loadLegalEntities() {
  const response = await adminApi.fetchLegalEntities()
  legalEntities.value = response.data
}

async function loadHolidays() {
  const response = await adminApi.fetchHolidays({ size: 50, sort: 'date,desc' })
  holidays.value = response.data.content
}

async function handleSubmit() {
  clear()
  submitting.value = true
  try {
    await adminApi.createHoliday(form.value)
    form.value = { legalEntityId: '', date: '', name: '' }
    await loadHolidays()
  } catch (err) {
    setFromError(err)
  } finally {
    submitting.value = false
  }
}

onMounted(() => {
  loadLegalEntities()
  loadHolidays()
})
</script>

<template>
  <div class="stack">
    <form class="card" @submit.prevent="handleSubmit">
      <h3>新增假日</h3>
      <div class="field">
        <label for="holiday-legal-entity">法人</label>
        <select id="holiday-legal-entity" v-model="form.legalEntityId" required>
          <option value="" disabled>請選擇法人</option>
          <option v-for="le in legalEntities" :key="le.id" :value="le.id">{{ le.name }}（{{ le.code }}）</option>
        </select>
      </div>
      <div class="field">
        <label for="holiday-date">日期</label>
        <input id="holiday-date" v-model="form.date" type="date" required />
      </div>
      <div class="field">
        <label for="holiday-name">名稱</label>
        <input id="holiday-name" v-model="form.name" type="text" required />
      </div>
      <p v-if="error" class="error-text">{{ error }}</p>
      <button class="btn btn-primary" type="submit" :disabled="submitting">新增</button>
    </form>

    <div class="card">
      <h3>假日清單</h3>
      <DataTable
        :columns="[
          { key: 'date', label: '日期' },
          { key: 'name', label: '名稱' },
          { key: 'legalEntityId', label: '法人' },
          { key: 'active', label: '狀態' },
        ]"
        :rows="holidays"
        empty-text="尚無假日資料。"
      >
        <template #cell-legalEntityId="{ value }">{{ legalEntityName(value) }}</template>
        <template #cell-active="{ value }">{{ value ? '啟用' : '停用' }}</template>
      </DataTable>
    </div>
  </div>
</template>
