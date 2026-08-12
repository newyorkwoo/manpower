export default [
  {
    path: 'approvals',
    name: 'approvals',
    component: () => import('./views/ApprovalsView.vue'),
    meta: { managerOnly: true },
  },
]
