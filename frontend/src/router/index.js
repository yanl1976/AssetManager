import { createRouter, createWebHistory } from 'vue-router'
import MainLayout from '../layout/MainLayout.vue'

const routes = [
  { path: '/login', name: 'Login', component: () => import('../views/Login.vue'), meta: { public: true } },
  {
    path: '/',
    component: MainLayout,
    redirect: '/dashboard',
    children: [
      { path: 'dashboard', name: 'Dashboard', component: () => import('../views/Dashboard.vue'), meta: { title: '驾驶舱' } },
      { path: 'assets', name: 'Assets', component: () => import('../views/AssetList.vue'), meta: { title: '资产台账' } },
      { path: 'operations', name: 'Operations', component: () => import('../views/Operations.vue'), meta: { title: '领用归还' } },
      { path: 'approvals', name: 'Approvals', component: () => import('../views/Approvals.vue'), meta: { title: '审批中心' } },
      { path: 'repairs', name: 'Repairs', component: () => import('../views/Repairs.vue'), meta: { title: '维修管理' } },
      { path: 'scrap', name: 'Scrap', component: () => import('../views/Scrap.vue'), meta: { title: '报废处置' } },
      { path: 'exchange', name: 'Exchange', component: () => import('../views/Exchange.vue'), meta: { title: '以旧换新' } },
      { path: 'stock', name: 'Stock', component: () => import('../views/Stock.vue'), meta: { title: '库存物资' } },
      { path: 'reports', name: 'Reports', component: () => import('../views/Reports.vue'), meta: { title: '报表中心' } },
      { path: 'basic/:resource', name: 'BasicData', component: () => import('../views/BasicData.vue') },
      { path: 'system', name: 'System', component: () => import('../views/System.vue'), meta: { title: '系统管理' } },
    ],
  },
  { path: '/:pathMatch(.*)*', redirect: '/' },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
})

router.beforeEach((to) => {
  const token = localStorage.getItem('am_token')
  if (!to.meta.public && !token) return { path: '/login', query: { redirect: to.fullPath } }
  if (to.path === '/login' && token) return { path: '/' }
  return true
})

export default router
