<script setup>
defineProps({
  message: { type: String, default: '系統暫時發生問題，請稍後再試一次。' },
})

function reload() {
  window.location.href = '/'
}
</script>

<template>
  <div class="error-page">
    <div class="card error-card">
      <p class="code">500</p>
      <h1>系統發生錯誤</h1>
      <p class="muted">{{ message }}</p>
      <button class="btn btn-primary" type="button" @click="reload">重新載入</button>
    </div>
  </div>
</template>

<style scoped>
.error-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(180deg, var(--color-ivory) 0%, var(--color-ivory-deep) 100%);
  padding: 1.5rem;
}

.error-card {
  width: 100%;
  max-width: 420px;
  text-align: center;
}

.code {
  font-family: var(--serif);
  font-size: 3.5rem;
  font-weight: 600;
  color: var(--color-bordeaux);
  margin: 0;
  line-height: 1;
}

h1 {
  margin-top: 0.6rem;
}

.muted {
  margin-bottom: 1.5rem;
}
</style>
