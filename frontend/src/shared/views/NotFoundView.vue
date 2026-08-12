<script setup>
import { useRouter } from 'vue-router'

const router = useRouter()

function goHome() {
  router.push({ name: 'punch' })
}
</script>

<template>
  <div class="error-page">
    <div class="card error-card">
      <p class="code">404</p>
      <h1>找不到這個頁面</h1>
      <p class="muted">您要前往的網址不存在，或已經被移動。</p>
      <button class="btn btn-primary" type="button" @click="goHome">回到首頁</button>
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
  color: var(--color-champagne-deep);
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
