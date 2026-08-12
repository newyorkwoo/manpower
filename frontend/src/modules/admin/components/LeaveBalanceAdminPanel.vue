<script setup>
import { ref } from 'vue'
import { useApiError } from '../../../shared/composables/useApiError'
import * as adminApi from '../api'

const searchEmployeeNo = ref('')
const balances = ref([])
const searched = ref(false)
const { error: searchError, setFromError: setSearchError, clear: clearSearchError } = useApiError('查無資料，請確認員工編號是否正確。')
const adjustForms = ref({})
const adjustingId = ref('')
const { error: adjustError, setFromError: setAdjustError } = useApiError('調整失敗，請稍後再試。')

function formFor(id) {
  if (!adjustForms.value[id]) {
    adjustForms.value[id] = { grantedDays: '', usedDays: '', reason: '' }
  }
  return adjustForms.value[id]
}

async function search() {
  clearSearchError()
  searched.value = false
  try {
    const response = await adminApi.fetchLeaveBalances(searchEmployeeNo.value.trim())
    balances.value = response.data
    searched.value = true
  } catch (err) {
    balances.value = []
    setSearchError(err)
  }
}

async function adjust(balance) {
  adjustError.value = ''
  adjustingId.value = balance.id
  try {
    const form = formFor(balance.id)
    await adminApi.adjustLeaveBalance(balance.id, {
      grantedDays: form.grantedDays === '' ? null : form.grantedDays,
      usedDays: form.usedDays === '' ? null : form.usedDays,
      reason: form.reason,
    })
    await search()
  } catch (err) {
    setAdjustError(err)
  } finally {
    adjustingId.value = ''
  }
}
</script>

<template>
  <div class="stack">
    <div class="card">
      <h3>查詢員工特休（及各假別）餘額</h3>
      <div class="row">
        <div class="field" style="flex: 1">
          <label for="lb-search">員工編號</label>
          <input id="lb-search" v-model="searchEmployeeNo" type="text" @keyup.enter="search" />
        </div>
      </div>
      <button class="btn btn-primary" type="button" :disabled="!searchEmployeeNo.trim()" @click="search">查詢</button>
      <p v-if="searchError" class="error-text">{{ searchError }}</p>
    </div>

    <div v-if="searched" class="card">
      <h3>餘額清單</h3>
      <p v-if="balances.length === 0" class="muted">查無餘額紀錄。</p>
      <div v-else class="stack">
        <div v-for="balance in balances" :key="balance.id" class="item card">
          <div class="item-header">
            <strong>{{ balance.leaveTypeName }}</strong>
            <span class="muted">{{ balance.periodStart }} ~ {{ balance.periodEnd }}</span>
          </div>
          <p class="muted">
            核發 {{ balance.grantedDays }} 天 · 已用 {{ balance.usedDays }} 天 · 剩餘 {{ balance.remainingDays }} 天
          </p>
          <div class="row">
            <div class="field" style="flex: 1">
              <label :for="`granted-${balance.id}`">調整後核發天數</label>
              <input :id="`granted-${balance.id}`" v-model="formFor(balance.id).grantedDays" type="number" step="0.5" :placeholder="String(balance.grantedDays)" />
            </div>
            <div class="field" style="flex: 1">
              <label :for="`used-${balance.id}`">調整後已用天數</label>
              <input :id="`used-${balance.id}`" v-model="formFor(balance.id).usedDays" type="number" step="0.5" :placeholder="String(balance.usedDays)" />
            </div>
          </div>
          <div class="field">
            <label :for="`reason-${balance.id}`">調整原因（必填）</label>
            <input :id="`reason-${balance.id}`" v-model="formFor(balance.id).reason" type="text" required />
          </div>
          <button
            class="btn btn-secondary"
            type="button"
            :disabled="adjustingId === balance.id || !formFor(balance.id).reason"
            @click="adjust(balance)"
          >
            送出調整
          </button>
        </div>
      </div>
      <p v-if="adjustError" class="error-text">{{ adjustError }}</p>
    </div>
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
  justify-content: space-between;
  margin-bottom: 0.3rem;
}
</style>
