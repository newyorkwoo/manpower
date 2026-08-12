<script setup>
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '../../auth/store'

const auth = useAuthStore()
const router = useRouter()
const route = useRoute()

const agreed = ref(false)
const submitting = ref(false)
const error = ref('')

async function handleAck() {
  error.value = ''
  submitting.value = true
  try {
    await auth.acknowledgePrivacyNotice()
    router.push(route.query.redirect || { name: 'punch' })
  } catch {
    error.value = '送出失敗，請稍後再試。'
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <main class="page">
    <div class="card notice-card">
      <h1>個人資料蒐集、處理及利用告知事項</h1>
      <p class="muted">依個人資料保護法第 8 條規定，蒐集您的個人資料前，向您告知下列事項：</p>

      <section>
        <h2>一、蒐集目的</h2>
        <p>人事管理、出勤管理及勞動基準法第 30 條所定出勤紀錄備置義務、請假與加班管理、法定通報與稽核。</p>
      </section>

      <section>
        <h2>二、個人資料之類別</h2>
        <ul>
          <li>基本識別資料：員工編號、姓名、身分證字號</li>
          <li>人事資料：所屬法人、部門、職務、到職／離職日期</li>
          <li>出勤紀錄：打卡時間、GPS 定位座標、裝置代碼</li>
          <li>請假、加班及補打卡申請內容（可能包含病假等健康相關資訊）</li>
        </ul>
      </section>

      <section>
        <h2>三、利用之期間、地區、對象及方式</h2>
        <ul>
          <li><strong>期間：</strong>僱傭關係存續期間，以及法令要求之保存期限（出勤紀錄至少 5 年）</li>
          <li><strong>地區：</strong>本公司營運所在地（台灣）</li>
          <li><strong>對象：</strong>本公司人資／直屬主管（於職務所需範圍內）、依法有權機關</li>
          <li><strong>方式：</strong>電子化系統處理，敏感欄位（如身分證字號、病假事由）採加密儲存</li>
        </ul>
      </section>

      <section>
        <h2>四、當事人權利</h2>
        <p>
          依個資法第 3 條，您得向本公司請求查詢或閱覽、製給複製本、補充或更正、
          停止蒐集處理利用、及刪除您的個人資料。行使權利請至「我的申請 → 個人資料」提出請求，
          或聯繫系統管理者。
        </p>
      </section>

      <section>
        <h2>五、不提供之影響</h2>
        <p>上述資料為建立勞動契約、履行出勤管理及勞動基準法義務所必要，若不提供，將無法建立帳號或完成打卡、請假等出勤管理作業。</p>
      </section>

      <label class="agree-row">
        <input v-model="agreed" type="checkbox" />
        我已閱讀並瞭解上述告知事項
      </label>

      <p v-if="error" class="error-text">{{ error }}</p>

      <button class="btn btn-primary btn-block" type="button" :disabled="!agreed || submitting" @click="handleAck">
        {{ submitting ? '送出中…' : '同意並繼續' }}
      </button>
    </div>
  </main>
</template>

<style scoped>
.page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(180deg, var(--color-ivory) 0%, var(--color-ivory-deep) 100%);
  padding: 1.5rem;
}

.notice-card {
  width: 100%;
  max-width: 640px;
  max-height: 90vh;
  overflow-y: auto;
}

.notice-card h1 {
  font-size: 1.3rem;
  margin-bottom: 0.3rem;
}

section {
  margin-top: 1.1rem;
}

section h2 {
  font-size: 1rem;
  margin-bottom: 0.4rem;
}

section p,
section ul {
  font-size: 0.92rem;
  color: var(--text-muted);
  line-height: 1.6;
}

section ul {
  padding-left: 1.3rem;
}

.agree-row {
  display: flex;
  align-items: center;
  gap: 0.5rem;
  margin-top: 1.4rem;
  font-weight: 600;
  cursor: pointer;
}

.agree-row input {
  width: 1.1rem;
  height: 1.1rem;
}

.btn-block {
  width: 100%;
  margin-top: 1rem;
}
</style>
