import { createRouter, createWebHistory } from 'vue-router'
import adminRoutes from '../modules/admin/routes'
import approvalsRoutes from '../modules/approvals/routes'
import attendanceRoutes from '../modules/attendance/routes'
import authRoutes from '../modules/auth/routes'
import { useAuthStore } from '../modules/auth/store'
import privacyRoutes from '../modules/privacy/routes'
import reportsRoutes from '../modules/reports/routes'

// 對齊後端 config/urls.py 用 include() 組合各 app 路由的模式：每個模組自己的
// routes.js 只匯出屬於自己的路由定義，這裡負責組裝成完整的路由表，而不是像舊版
// 一樣所有路由都攤平寫在單一檔案裡。
const routes = [
  ...authRoutes,
  ...privacyRoutes,
  {
    path: '/',
    component: () => import('../layouts/AppLayout.vue'),
    children: [
      { path: '', redirect: { name: 'punch' } },
      ...attendanceRoutes,
      { path: 'requests', name: 'requests', component: () => import('../views/RequestsView.vue') },
      ...approvalsRoutes,
      ...reportsRoutes,
      ...adminRoutes,
    ],
  },
  {
    path: '/:pathMatch(.*)*',
    name: 'not-found',
    component: () => import('../shared/views/NotFoundView.vue'),
    meta: { public: true },
  },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
})

router.beforeEach(async (to) => {
  const auth = useAuthStore()

  if (!to.meta.public && !auth.isAuthenticated) {
    return { name: 'login', query: { redirect: to.fullPath } }
  }

  if (to.name === 'login' && auth.isAuthenticated) {
    return { name: 'punch' }
  }

  if (auth.isAuthenticated && !auth.meLoaded) {
    try {
      await auth.fetchMe()
    } catch {
      auth.logout()
      return { name: 'login', query: { redirect: to.fullPath } }
    }
  }

  if (auth.isAuthenticated && auth.needsPrivacyNoticeAck && to.name !== 'privacy-notice') {
    return { name: 'privacy-notice', query: { redirect: to.fullPath } }
  }

  if (to.name === 'privacy-notice' && auth.isAuthenticated && !auth.needsPrivacyNoticeAck) {
    return { name: 'punch' }
  }

  if (to.meta.managerOnly && !auth.isManager) {
    return { name: 'punch' }
  }

  if (to.meta.adminOnly && !auth.isAdmin) {
    return { name: 'punch' }
  }

  return true
})

export default router
