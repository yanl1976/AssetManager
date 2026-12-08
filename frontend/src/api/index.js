import request from './request'

export const publicApi = {
  search: (keyword) => request.get('/public/search', { params: { keyword } }),
  personAssets: (personName) => request.get('/public/person-assets', { params: { personName } }),
  asset: (assetNo) => request.get('/public/asset', { params: { assetNo } }),
}

export const authApi = {
  login: (data) => request.post('/auth/login', data),
  me: () => request.get('/auth/me'),
  changePassword: (data) => request.post('/auth/change-password', data),
}

export const assetApi = {
  page: (params) => request.get('/assets/page', { params }),
  get: (id) => request.get(`/assets/${id}`),
  create: (data) => request.post('/assets', data),
  update: (id, data) => request.put(`/assets/${id}`, data),
  remove: (id) => request.delete(`/assets/${id}`),
  nextNo: (categoryId) => request.get('/assets/next-no', { params: { categoryId } }),
  depts: () => request.get('/assets/depts'),
  exportUrl: '/api/v1/assets/export',
  importUrl: '/api/v1/assets/import',
}

export const operationApi = {
  borrow: (data) => request.post('/operations/borrow', data),
  returnAsset: (data) => request.post('/operations/return', data),
  transfer: (data) => request.post('/operations/transfer', data),
  approvals: () => request.get('/operations/approvals'),
  approvedApprovals: () => request.get('/operations/approvals/approved'),
  deleteApproval: (id) => request.delete(`/operations/approvals/${id}`),
  reviewApproval: (data) => request.post('/operations/approvals/review', data),
  transactions: (params) => request.get('/operations/transactions', { params }),
  transactionsPage: (params) => request.get('/operations/transactions/page', { params }),
  clearTransactions: () => request.delete('/operations/transactions'),
  repairs: (params) => request.get('/operations/repairs', { params }),
  saveRepair: (data) => request.post('/operations/repairs', data),
  startRepair: (data) => request.post('/operations/repairs/start', data),
  finishRepair: (data) => request.post('/operations/repairs/finish', data),
  deleteRepair: (id) => request.delete(`/operations/repairs/${id}`),
  scrap: (params) => request.get('/operations/scrap', { params }),
  applyScrap: (data) => request.post('/operations/scrap', data),
  reviewScrap: (data) => request.post('/operations/scrap/review', data),
  cancelScrap: (id) => request.delete(`/operations/scrap/${id}`),
  scrapWarehouse: (params) => request.get('/operations/scrap/warehouse', { params }),
  disposeScrap: (data) => request.post('/operations/scrap/dispose', data),
  exchange: (params) => request.get('/operations/exchange', { params }),
  applyExchange: (data) => request.post('/operations/exchange', data),
  reviewExchange: (data) => request.post('/operations/exchange/review', data),
}

export const stockApi = {
  items: (params) => request.get('/stock/items', { params }),
  warnings: () => request.get('/stock/warnings'),
  createItem: (data) => request.post('/stock/items', data),
  updateItem: (id, data) => request.put(`/stock/items/${id}`, data),
  deleteItem: (id) => request.delete(`/stock/items/${id}`),
  move: (data) => request.post('/stock/move', data),
  records: (params) => request.get('/stock/records', { params }),
}

export const personApi = {
  byOrg: (orgId, keyword) => request.get('/persons/by-org', { params: { orgId, keyword } }),
  search: (keyword) => request.get('/persons/search', { params: { keyword } }),
  list: () => request.get('/persons/list'),
  countsByOrg: () => request.get('/persons/counts-by-org'),
  create: (data) => request.post('/persons', data),
  update: (id, data) => request.put(`/persons/${id}`, data),
  remove: (id) => request.delete(`/persons/${id}`),
  personAssets: (id) => request.get(`/persons/${id}/assets`),
  personTransactions: (id) => request.get(`/persons/${id}/transactions`),
  exportCsv: () => request.get('/persons/export', { responseType: 'blob' }),
  importCsv: (file) => {
    const form = new FormData(); form.append('file', file)
    return request.post('/persons/import', form, { headers: { 'Content-Type': 'multipart/form-data' } })
  },
}

export const organizationApi = {
  tree: () => request.get('/organizations/tree'),
  scope: () => request.get('/organizations/scope'),
  create: (data) => request.post('/organizations', data),
  update: (id, data) => request.put(`/organizations/${id}`, data),
  remove: (id) => request.delete(`/organizations/${id}`),
}

export const yzjApi = {
  syncContacts: () => request.post('/yunzhijia/sync-contacts'),
}

export const reportApi = {
  overview: (params) => request.get('/reports/overview', { params }),
  byType: (params) => request.get('/reports/by-type', { params }),
  depreciation: (params) => request.get('/reports/depreciation', { params }),
  byCategory: (params) => request.get('/reports/by-category', { params }),
  byOrganization: () => request.get('/reports/by-organization'),
}

export const systemApi = {
  info: () => request.get('/system/info'),
  version: () => request.get('/system/version'),
  users: () => request.get('/system/users'),
  createUser: (data) => request.post('/system/users', data),
  updateUser: (id, data) => request.put(`/system/users/${id}`, data),
  deleteUser: (id) => request.delete(`/system/users/${id}`),
  roles: () => request.get('/system/roles'),
  logs: (params) => request.get('/system/logs', { params }),
  clearLogs: () => request.delete('/system/logs'),
  configs: () => request.get('/system/configs'),
  saveConfig: (data) => request.put('/system/configs', data),
  settings: () => request.get('/system/settings'),
  systemInit: (data) => request.post('/system/init', data),
  saveSetting: (data) => request.put('/system/settings', data),
  backups: () => request.get('/system/backups'),
  createBackup: () => request.post('/system/backups'),
  downloadBackup: (fileName) => request.get('/system/backups/download', { params: { fileName }, responseType: 'blob' }),
  restoreBackup: (fileName) => request.post('/system/backups/restore', null, { params: { fileName } }),
  deleteBackup: (fileName) => request.delete('/system/backups', { params: { fileName } }),
  backupSchedule: () => request.get('/system/backup-schedule'),
  saveBackupSchedule: (data) => request.put('/system/backup-schedule', data),
}

export const fileApi = {
  uploadUrl: '/api/v1/files/upload',
}

export const genericApi = {
  list: (path) => request.get(`/${path}/list`),
  get: (path, id) => request.get(`/${path}/${id}`),
  create: (path, data) => request.post(`/${path}`, data),
  update: (path, id, data) => request.put(`/${path}/${id}`, data),
  remove: (path, id) => request.delete(`/${path}/${id}`),
}
