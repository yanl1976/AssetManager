import { createRouter, createWebHistory } from 'vue-router'
import MainLayout from '../layout/MainLayout.vue'

const routes = [
  { path: '/login', name: 'Login', component: () => import('../views/Login.vue'), meta: { public: true } },
  { path: '/public-search', name: 'PublicSearch', component: () => import('../views/PublicSearch.vue'), meta: { public: true, title: '设备检索' } },
  { path: '/persons/select', name: 'PersonSelect', component: () => import('../views/PersonSelect.vue'), meta: { public: true, title: '选择员工' } },
  { path: '/persons-card', name: 'PersonsCard', component: () => import('../views/PersonsCard.vue'), meta: { title: '员工卡片', standalone: true } },
  {
    path: '/',
    component: MainLayout,
    redirect: '/assets',
    children: [
      { path: 'dashboard', name: 'Dashboard', component: () => import('../views/Dashboard.vue'), meta: { title: '仪表盘' } },
      { path: 'assets', name: 'Assets', component: () => import('../views/AssetList.vue'), meta: { title: '资产台账' } },
      { path: 'asset-categories', name: 'Categories', component: () => import('../views/Categories.vue'), meta: { title: '资产分类' } },
      { path: 'assets/add', name: 'AssetAdd', component: () => import('../views/AssetForm.vue'), meta: { title: '新增资产', mode: 'add' } },
      { path: 'assets/edit/:id', name: 'AssetEdit', component: () => import('../views/AssetForm.vue'), meta: { title: '编辑资产', mode: 'edit' } },
      { path: 'assets/view/:id', name: 'AssetView', component: () => import('../views/AssetDetail.vue'), meta: { title: '资产详情' } },
      { path: 'assets/borrow', name: 'AssetBorrow', component: () => import('../views/AssetBorrow.vue'), meta: { title: '资产借用' } },
      { path: 'assets/return', name: 'AssetReturn', component: () => import('../views/AssetReturn.vue'), meta: { title: '资产归还' } },
      { path: 'approvals', name: 'Approvals', component: () => import('../views/Approvals.vue'), meta: { title: '审批管理' } },
      { path: 'assets/scrap', name: 'AssetScrap', component: () => import('../views/Scrap.vue'), meta: { title: '资产报废' } },
      { path: 'repairs', name: 'Repairs', component: () => import('../views/Repairs.vue'), meta: { title: '设备维修' } },
      { path: 'repairs/add', name: 'RepairAdd', component: () => import('../views/RepairForm.vue'), meta: { title: '新建维修', mode: 'add' } },
      { path: 'repairs/edit/:id', name: 'RepairEdit', component: () => import('../views/RepairForm.vue'), meta: { title: '编辑维修', mode: 'edit' } },
      { path: 'repairs/view/:id', name: 'RepairView', component: () => import('../views/RepairView.vue'), meta: { title: '维修详情' } },
      { path: 'tool/exchange', name: 'ToolExchange', component: () => import('../views/Exchange.vue'), meta: { title: '工具以旧换新' } },
      { path: 'tool/exchange/list', name: 'ToolExchangeList', component: () => import('../views/ExchangeList.vue'), meta: { title: '以旧换新列表' } },
      { path: 'tool/exchange/review/:id', name: 'ToolExchangeReview', component: () => import('../views/ExchangeReview.vue'), meta: { title: '以旧换新审批' } },
      { path: 'stock/simple', name: 'StockSimple', component: () => import('../views/Stock.vue'), meta: { title: '物资管理' } },
      { path: 'warehouse', name: 'Warehouse', component: () => import('../views/Warehouse.vue'), meta: { title: '废旧物资' } },
      { path: 'suppliers', name: 'Suppliers', component: () => import('../views/BasicData.vue'), meta: { title: '供应商管理', resource: 'suppliers' } },
      { path: 'reports', name: 'Reports', component: () => import('../views/Reports.vue'), meta: { title: '报表统计' } },
      { path: 'system', name: 'System', component: () => import('../views/System.vue'), meta: { title: '系统管理' } },
      { path: 'organizations', name: 'Organizations', component: () => import('../views/Organizations.vue'), meta: { title: '组织架构' } },
      { path: 'transactions', name: 'Transactions', component: () => import('../views/Transactions.vue'), meta: { title: '变动记录' } },
      { path: 'users', name: 'Users', component: () => import('../views/Users.vue'), meta: { title: '用户管理' } },
      { path: 'logs', name: 'Logs', component: () => import('../views/Logs.vue'), meta: { title: '操作日志' } },
      { path: 'backup', name: 'Backup', component: () => import('../views/Backup.vue'), meta: { title: '数据备份' } },
      { path: 'code-rules', name: 'CodeRules', component: () => import('../views/BasicData.vue'), meta: { title: '编码规则', resource: 'code-rules' } },
      { path: 'system/init', name: 'SystemInit', component: () => import('../views/SystemInit.vue'), meta: { title: '系统初始化' } },
      { path: 'basic/:resource', name: 'BasicData', component: () => import('../views/BasicData.vue') },
      { path: 'operations', name: 'Operations', component: () => import('../views/Operations.vue'), meta: { title: '领用归还（兼容）' } },
      { path: 'exchange', name: 'ExchangeLegacy', component: () => import('../views/Exchange.vue'), meta: { title: '以旧换新（兼容）' } },
      { path: 'stock', name: 'StockLegacy', component: () => import('../views/Stock.vue'), meta: { title: '库存物资（兼容）' } },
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
  if (to.path === '/login' && token) return { path: '/assets' }
  return true
})

export default router
