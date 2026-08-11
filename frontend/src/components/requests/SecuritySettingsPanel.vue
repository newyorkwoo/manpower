<script setup>
import { ref } from 'vue'
import apiClient from '../../api/client'
import { useAuthStore } from '../../stores/auth'

const auth = useAuthStore()

const setupData = ref(null)
const confirmCode = ref('')
const disablePassword = ref('')
const busy = ref(false)
const error = ref('')
const notice = ref('')

async function startSetup() {
  error.value = ''
  notice.value = ''
  busy.value = true
  try {
    const response = await apiClient.post('/api/auth/mfa/setup/')
    setupData.value = response.data
  } catch {
    error.value = '無法啟動設定，請稍後再試。'
  } finally {
    busy.value = false
  }
}

async function confirmSetup() {
  error.value = ''
  busy.value = true
  try {
    await apiClient.post('/api/auth/mfa/confirm/', { code: confirmCode.value.trim() })
    setupData.value = null
    confirmCode.value = ''
    notice.value = '多因子驗證已啟用，之後登入需一併輸入驗證碼。'
    await auth.fetchMe()
  } catch (err) {
    error.value = err.response?.data?.detail || '驗證碼錯誤，請重新確認。'
  } finally {
    busy.value = false
  }
}

async function disableMfa() {
  error.value = ''
  busy.value = true
  try {
    await apiClient.post('/api/auth/mfa/disable/', { password: disablePassword.value })
    disablePassword.value = ''
    notice.value = '多因子驗證已停用。'
    await auth.fetchMe()
  } catch (err) {
    error.value = err.response?.data?.detail || '停用失敗，請確認密碼是否正確。'
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <div class="stack">
    <div class="card">
      <h3>多因子驗證（MFA）</h3>
      <p class="muted">
        建議管理者角色帳號啟用：登入時除了密碼，還需輸入驗證器 App（如 Google Authenticator）產生的驗證碼。
      </p>

      <p v-if="notice" class="muted">{{ notice }}</p>
      <p v-if="error" class="error-text">{{ error }}</p>

      <template v-if="auth.me?.mfa_enabled">
        <span class="badge badge-approved">已啟用</span>
        <div class="field" style="margin-top: 1rem">
          <label for="disable-password">輸入密碼以停用</label>
          <input id="disable-password" v-model="disablePassword" type="password" autocomplete="current-password" />
        </div>
        <button class="btn btn-secondary" type="button" :disabled="busy || !disablePassword" @click="disableMfa">
          停用多因子驗證
        </button>
      </template>

      <template v-else-if="!setupData">
        <span class="badge badge-pending">尚未啟用</span>
        <div>
          <button class="btn btn-primary" type="button" :disabled="busy" style="margin-top: 1rem" @click="startSetup">
            啟用多因子驗證
          </button>
        </div>
      </template>

      <template v-else>
        <p class="muted">請用驗證器 App 掃描以下 QR Code，或手動輸入金鑰：</p>
        <img :src="setupData.qr_code" alt="MFA QR Code" width="200" height="200" />
        <p class="muted"><code>{{ setupData.secret }}</code></p>
        <div class="field">
          <label for="confirm-code">輸入驗證器 App 顯示的 6 位數驗證碼</label>
          <input id="confirm-code" v-model="confirmCode" type="text" inputmode="numeric" />
        </div>
        <button class="btn btn-primary" type="button" :disabled="busy || !confirmCode" @click="confirmSetup">
          確認並啟用
        </button>
      </template>
    </div>
  </div>
</template>
