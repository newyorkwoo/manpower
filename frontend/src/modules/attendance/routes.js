export default [
  { path: 'punch', name: 'punch', component: () => import('./views/PunchView.vue') },
  {
    path: 'anomalies',
    name: 'anomalies',
    component: () => import('./views/AnomaliesView.vue'),
    meta: { managerOnly: true },
  },
]
