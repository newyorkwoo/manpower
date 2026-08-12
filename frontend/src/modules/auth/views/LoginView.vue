<script setup>
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '../store'

const employeeNo = ref('')
const password = ref('')
const mfaCode = ref('')
const mfaRequired = ref(false)
const error = ref('')
const loading = ref(false)

const auth = useAuthStore()
const router = useRouter()
const route = useRoute()

async function handleSubmit() {
  error.value = ''
  loading.value = true
  try {
    await auth.login(employeeNo.value.trim(), password.value, mfaRequired.value ? mfaCode.value.trim() : undefined)
    router.push(route.query.redirect || { name: 'punch' })
  } catch (err) {
    if (err.response?.data?.mfa_required) {
      mfaRequired.value = true
      error.value = err.response.data.detail || '請輸入多因子驗證碼。'
    } else if (err.response?.status === 401) {
      error.value = '員工編號或密碼錯誤。'
    } else {
      error.value = '登入失敗，請稍後再試。'
    }
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <main class="page">
    <form class="card login-card" @submit.prevent="handleSubmit">
      <h1>人力資源出勤系統</h1>
      <p class="muted">請使用員工編號登入</p>

      <div class="field">
        <label for="employee_no">員工編號</label>
        <input
          id="employee_no"
          v-model="employeeNo"
          type="text"
          autocomplete="username"
          required
          :disabled="mfaRequired"
        />
      </div>

      <div class="field">
        <label for="password">密碼</label>
        <input
          id="password"
          v-model="password"
          type="password"
          autocomplete="current-password"
          required
          :disabled="mfaRequired"
        />
      </div>

      <div v-if="mfaRequired" class="field">
        <label for="mfa_code">驗證碼</label>
        <input
          id="mfa_code"
          v-model="mfaCode"
          type="text"
          inputmode="numeric"
          autocomplete="one-time-code"
          placeholder="請輸入驗證器 App 顯示的 6 位數驗證碼"
          required
        />
      </div>

      <p v-if="error" class="error-text">{{ error }}</p>

      <button class="btn btn-primary btn-block" type="submit" :disabled="loading">
        {{ loading ? '登入中…' : '登入' }}
      </button>
    </form>
  </main>
</template>

<style scoped>
.page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(180deg, var(--color-ivory) 0%, var(--color-ivory-deep) 100%);
  padding: 1rem;
}

.login-card {
  width: 100%;
  max-width: 380px;
  text-align: center;
}

.login-card h1 {
  font-size: 1.5rem;
}

.login-card .muted {
  margin-bottom: 1.5rem;
}
</style>
