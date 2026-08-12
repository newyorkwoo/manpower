export default [
  {
    path: 'admin',
    name: 'admin',
    component: () => import('./views/AdminView.vue'),
    meta: { adminOnly: true },
  },
]
