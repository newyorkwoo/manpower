import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '../stores/auth'

const routes = [
  {
    path: '/login',
    name: 'login',
    component: () => import('../views/LoginView.vue'),
    meta: { public: true },
  },
  {
    path: '/privacy-notice',
    name: 'privacy-notice',
    component: () => import('../views/PrivacyNoticeView.vue'),
  },
  {
    path: '/',
    component: () => import('../layouts/AppLayout.vue'),
    children: [
      { path: '', redirect: { name: 'punch' } },
      { path: 'punch', name: 'punch', component: () => import('../views/PunchView.vue') },
      { path: 'requests', name: 'requests', component: () => import('../views/RequestsView.vue') },
      {
        path: 'approvals',
        name: 'approvals',
        component: () => import('../views/ApprovalsView.vue'),
        meta: { managerOnly: true },
      },
      {
        path: 'anomalies',
        name: 'anomalies',
        component: () => import('../views/AnomaliesView.vue'),
        meta: { managerOnly: true },
      },
      {
        path: 'reports',
        name: 'reports',
        component: () => import('../views/ReportsView.vue'),
        meta: { managerOnly: true },
      },
    ],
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

  return true
})

export default router
