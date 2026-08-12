<script setup>
import { onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '../modules/auth/store'

const auth = useAuthStore()
const router = useRouter()

const adminUrl = `${import.meta.env.VITE_API_BASE_URL || 'http://localhost:8000'}/admin/`

onMounted(() => {
  if (!auth.meLoaded) {
    auth.fetchMe()
  }
})

function handleLogout() {
  auth.logout()
  router.push({ name: 'login' })
}
</script>

<template>
  <div class="shell">
    <header class="nav">
      <div class="brand">人力資源出勤系統</div>
      <nav class="links">
        <router-link :to="{ name: 'punch' }">打卡</router-link>
        <router-link :to="{ name: 'requests' }">我的申請</router-link>
        <router-link v-if="auth.isManager" :to="{ name: 'approvals' }">簽核佇列</router-link>
        <router-link v-if="auth.isManager" :to="{ name: 'anomalies' }">異常審核</router-link>
        <router-link v-if="auth.isManager" :to="{ name: 'reports' }">報表</router-link>
        <a v-if="auth.isAdmin" :href="adminUrl" target="_blank" rel="noopener noreferrer">系統管理</a>
      </nav>
      <div class="profile">
        <span class="who">{{ auth.displayName }}<span v-if="auth.departmentName"> · {{ auth.departmentName }}</span></span>
        <button class="btn btn-secondary" type="button" @click="handleLogout">登出</button>
      </div>
    </header>
    <main class="content">
      <router-view />
    </main>
  </div>
</template>

<style scoped>
.shell {
  min-height: 100vh;
  background: var(--bg);
}

.nav {
  background: var(--text-h);
  color: white;
  border-bottom: 2px solid var(--color-champagne);
  display: flex;
  align-items: center;
  gap: 1.5rem;
  padding: 0.9rem 1.5rem;
  flex-wrap: wrap;
}

.brand {
  font-family: var(--serif);
  font-weight: 600;
  font-size: 1.15rem;
  letter-spacing: 0.02em;
}

.links {
  display: flex;
  gap: 1rem;
  flex: 1;
}

.links a {
  color: rgba(255, 255, 255, 0.75);
  text-decoration: none;
  font-weight: 600;
  padding: 0.3em 0.2em;
  border-bottom: 2px solid transparent;
}

.links a:hover {
  color: white;
}

.links a.router-link-active {
  color: white;
  border-bottom-color: var(--color-champagne);
}

.profile {
  display: flex;
  align-items: center;
  gap: 0.8rem;
}

.who {
  font-size: 0.9rem;
}

.profile .btn-secondary {
  background: rgba(255, 255, 255, 0.9);
}

.content {
  max-width: 960px;
  margin: 0 auto;
  padding: 1.5rem;
}
</style>
