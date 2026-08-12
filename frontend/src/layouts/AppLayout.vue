<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '../modules/auth/store'

const auth = useAuthStore()
const router = useRouter()

const navOpen = ref(false)

onMounted(() => {
  if (!auth.meLoaded) {
    auth.fetchMe()
  }
})

router.afterEach(() => {
  navOpen.value = false
})

function handleLogout() {
  auth.logout()
  router.push({ name: 'login' })
}
</script>

<template>
  <div class="shell">
    <header class="nav">
      <div class="nav-top">
        <div class="brand">人力資源出勤系統</div>
        <button
          class="nav-toggle"
          type="button"
          :aria-expanded="navOpen"
          aria-label="開啟導覽選單"
          @click="navOpen = !navOpen"
        >
          <span />
          <span />
          <span />
        </button>
      </div>
      <nav class="links" :class="{ open: navOpen }">
        <router-link :to="{ name: 'punch' }">打卡</router-link>
        <router-link :to="{ name: 'requests' }">我的申請</router-link>
        <router-link v-if="auth.isManager" :to="{ name: 'approvals' }">簽核佇列</router-link>
        <router-link v-if="auth.isManager" :to="{ name: 'anomalies' }">異常審核</router-link>
        <router-link v-if="auth.isManager" :to="{ name: 'reports' }">報表</router-link>
        <router-link v-if="auth.isAdmin" :to="{ name: 'admin' }">系統管理</router-link>
      </nav>
      <div class="profile" :class="{ open: navOpen }">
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

.nav-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.brand {
  font-family: var(--serif);
  font-weight: 600;
  font-size: 1.15rem;
  letter-spacing: 0.02em;
}

.nav-toggle {
  display: none;
  flex-direction: column;
  justify-content: center;
  gap: 4px;
  width: 34px;
  height: 34px;
  background: transparent;
  border: 1px solid rgba(255, 255, 255, 0.35);
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.nav-toggle span {
  display: block;
  width: 16px;
  height: 1.5px;
  margin: 0 auto;
  background: white;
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

@media (max-width: 768px) {
  .nav {
    padding: 0.8rem 1.1rem;
    gap: 0.75rem;
  }

  .nav-toggle {
    display: flex;
  }

  .links,
  .profile {
    display: none;
    width: 100%;
    flex-direction: column;
    align-items: stretch;
    gap: 0.25rem;
  }

  .links.open,
  .profile.open {
    display: flex;
  }

  .links a {
    padding: 0.65em 0.4em;
    border-bottom: 1px solid rgba(255, 255, 255, 0.12);
  }

  .links a.router-link-active {
    border-bottom-color: rgba(255, 255, 255, 0.12);
    background: rgba(255, 255, 255, 0.06);
  }

  .profile {
    padding-top: 0.5rem;
    border-top: 1px solid rgba(255, 255, 255, 0.15);
    justify-content: space-between;
  }

  .content {
    padding: 1rem;
  }
}
</style>
