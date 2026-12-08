<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { assetApi, genericApi, operationApi, organizationApi, publicApi, personApi, reportApi } from '../api'
import { useUserStore } from '../store/user'

const router = useRouter()
const userStore = useUserStore()
const filters = reactive({ keyword: '', status: '', orgId: null, orgIds: '', categoryId: null, dept: '' })
const pageData = ref({ records: [], total: 0 })
const overview = ref({ assetCount: 0, byStatus: {} })
const loading = ref(false)
const current = ref(1)
const size = ref(12)
const jumpPage = ref(1)
const selectedIds = ref([])

const dialogVisible = ref(false)
const form = ref({})
const drawerEdit = ref(false)
const detailVisible = ref(false)
const detail = ref(null)
const detailLoading = ref(false)
const transactions = ref([])
const repairs = ref([])
const personResults = ref([])
const actionVisible = ref(false)
const actionType = ref('borrow')
const actionForm = ref({})
const actionAsset = ref(null)
const uploadHeaders = computed(() => ({ Authorization: `Bearer ${localStorage.getItem('am_token') || ''}` }))
const statuses = ref([])
const organizations = ref([])
const orgTree = ref([])
const categories = ref([])
const depts = ref([])
const quickOrgs = ref([])
const activeQuick = ref('all')
const transferVisible = ref(false)
const transferForm = ref({})
const transferPersonResults = ref([])

const titleSuffix = computed(() => {
  if (activeQuick.value !== 'all') {
    const q = quickOrgs.value.find(x => x.key === activeQuick.value)
    if (q) return `- ${q.name}`
  }
  if (filters.keyword) return '- 搜索结果'
  return '- 全部'
})

function flattenOrgs(nodes, out = []) {
  for (const n of nodes || []) {
    out.push(n)
    flattenOrgs(n.children, out)
  }
  return out
}

async function loadOptions() {
  try {
    const [s, o, c, tree] = await Promise.all([
      genericApi.list('asset-statuses'), genericApi.list('organizations'),
      genericApi.list('asset-categories'), organizationApi.tree(),
    ])
    statuses.value = s || []
    organizations.value = o || []
    categories.value = c || []
    orgTree.value = tree || []

    const all = flattenOrgs(orgTree.value)
    // 旧系统 app.py:1336-1338：快速筛选按钮只取 org_type=GROUP / COMPANY，部门不进按钮
    const list = [{ key: 'all', name: '全部', ids: '' }]
    // 旧系统：集团(main_org_id)只筛总部自身 app.py:1290-1292；公司(org_id)只筛该公司
    for (const o of all.filter(x => x.orgType === 'GROUP' || x.orgType === 'COMPANY')) {
      list.push({ key: 'org-' + o.id, name: o.name, ids: String(o.id) })
    }
    quickOrgs.value = list
    // 旧系统 dept_orgs = DEPT + COMPANY（app.py:1341-1344），用于部门下拉
    depts.value = all.filter(o => o.orgType === 'DEPT' || o.orgType === 'COMPANY')
      .map(o => o.name).filter(Boolean)
  } catch { /* 已在请求层提示 */ }
}

async function load() {
  loading.value = true
  try {
    const params = {
      current: current.value, size: size.value,
      keyword: filters.keyword || undefined, status: filters.status || undefined,
      orgId: filters.orgId || undefined, categoryId: filters.categoryId || undefined,
      dept: filters.dept || undefined, orgIds: filters.orgIds || undefined,
    }
    pageData.value = await assetApi.page(params)
    jumpPage.value = current.value
  } catch {
    pageData.value = { records: [], total: 0 }
  } finally {
    loading.value = false
  }
}

const kpiCards = computed(() => {
  const by = overview.value.byStatus || {}
  return [
    { label: '资产总数', value: overview.value.assetCount ?? pageData.value.total, tone: 'blue', icon: '▦' },
    { label: '在库', value: by['在库'] || 0, tone: 'green', icon: '✓' },
    { label: '已借出', value: by['已借出'] || 0, tone: 'amber', icon: '⇄' },
    { label: '维修中', value: by['维修中'] || 0, tone: 'indigo', icon: '⚒' },
  ]
})

function quickFilter(q) {
  activeQuick.value = q.key
  filters.orgIds = q.ids
  filters.orgId = null
  current.value = 1
  load()
}

function reset() {
  Object.assign(filters, { keyword: '', status: '', orgId: null, orgIds: '', categoryId: null, dept: '' })
  activeQuick.value = 'all'
  current.value = 1
  load()
}

function jumpToPage() {
  const max = Math.max(1, Math.ceil(pageData.value.total / size.value))
  const target = Number(jumpPage.value)
  if (!Number.isInteger(target) || target < 1 || target > max) {
    ElMessage.warning(`页码需在 1~${max} 之间`)
    jumpPage.value = current.value
    return
  }
  if (target === current.value) return
  current.value = target
  load()
}

function openCreate() {
  form.value = { status: '在库', quantity: 1 }
  dialogVisible.value = true
}

async function save() {
  if (!form.value.assetNo || !form.value.name) {
    ElMessage.warning('资产编号与名称必填')
    return
  }
  try {
    await assetApi.create(form.value)
    ElMessage.success('新增成功')
    dialogVisible.value = false
    load()
  } catch (error) {
    ElMessage.error(error.message || '保存失败')
  }
}

async function remove(row) {
  await ElMessageBox.confirm(`确认删除资产 ${row.assetNo}？`, '提示', { type: 'warning' })
  await assetApi.remove(row.id)
  ElMessage.success('已删除')
  load()
}

function openDetail(row, edit = false) {
  detail.value = { ...row }
  drawerEdit.value = edit
  if (edit) form.value = { ...row }
  detailVisible.value = true
  loadDetail()
}

async function loadDetail() {
  if (!detail.value?.id) return
  detailLoading.value = true
  try {
    const fresh = await assetApi.get(detail.value.id)
    detail.value = fresh
    if (drawerEdit.value) form.value = { ...fresh, ...(form.value || {}) }
  } catch { /* 请求层已提示 */ }
  try { transactions.value = await operationApi.transactions({ assetId: detail.value.id }) } catch { transactions.value = [] }
  try { repairs.value = await operationApi.repairs({ assetId: detail.value.id }) } catch { repairs.value = [] }
  detailLoading.value = false
}

function startDrawerEdit() {
  form.value = { ...detail.value }
  drawerEdit.value = true
}

function cancelDrawerEdit() {
  drawerEdit.value = false
  form.value = {}
  loadDetail()
}

async function closeDrawer() {
  if (drawerEdit.value) {
    try { await ElMessageBox.confirm('放弃当前修改并关闭抽屉？', '提示', { type: 'warning' }) }
    catch { return }
  }
  drawerEdit.value = false
  detailVisible.value = false
}

async function saveDrawerEdit() {
  if (!form.value.assetNo || !form.value.name) { ElMessage.warning('资产编号与名称必填'); return }
  try {
    await assetApi.update(detail.value.id, form.value)
    ElMessage.success('保存成功')
    drawerEdit.value = false
    await loadDetail()
    load()
  } catch (error) { ElMessage.error(error.message || '保存失败') }
}

async function queryKeeper(keyword, callback) {
  if (!keyword) { callback([]); return }
  try {
    const data = await personApi.search(keyword)
    callback((data || []).map(p => ({ ...p, value: p.name })))
  } catch { callback([]) }
}
function pickKeeper(person) {
  form.value.dept = person.dept || person.orgName || ''
}

function detailStep(delta) {
  const list = pageData.value.records || []
  const index = list.findIndex(x => String(x.id) === String(detail.value?.id))
  const target = list[index + delta]
  if (target) openDetail(target)
}

function openAction(type, row) {
  actionType.value = type
  personResults.value = []
  actionAsset.value = row || detail.value || null
  const a = actionAsset.value || {}
  const today = new Date().toISOString().slice(0, 10)
  if (type === 'borrow') actionForm.value = { assetNo: a.assetNo, assetName: a.name, toUser: '', toDept: '', borrowDate: today, remark: '' }
  else if (type === 'return') actionForm.value = { assetNo: a.assetNo, assetName: a.name, keeper: a.keeper || '', handler: '张东', returnDate: today, remark: '' }
  else if (type === 'repair') actionForm.value = { assetId: a.id, assetNo: a.assetNo, assetName: a.name, repairType: '故障维修', repairDate: today, repairMethod: '送修', repairVendor: '', repairDesc: '' }
  else actionForm.value = { assetId: a.id, assetNo: a.assetNo, assetName: a.name, scrapReason: '', assetCondition: '' }
  actionVisible.value = true
}

async function searchPerson(kw) {
  if (!kw) { personResults.value = []; return }
  try { personResults.value = await personApi.search(kw) || [] } catch { personResults.value = [] }
}
function pickPerson(person) {
  actionForm.value.toUser = person.name
  actionForm.value.toPersonId = person.id || null
  actionForm.value.toDept = person.dept || person.orgName || ''
  personResults.value = []
}

async function submitAction() {
  const a = actionAsset.value || detail.value
  try {
    if (actionType.value === 'borrow') {
      if (!actionForm.value.toUser) { ElMessage.warning('请输入借用人'); return }
      await operationApi.borrow({ assetId: a.id, toUser: actionForm.value.toUser, toPersonId: actionForm.value.toPersonId, toDept: actionForm.value.toDept, applyDate: actionForm.value.borrowDate, remark: actionForm.value.remark })
      ElMessage.success('借用已提交')
    } else if (actionType.value === 'return') {
      await operationApi.returnAsset({ assetId: a.id, handler: actionForm.value.handler || '张东', handleDate: actionForm.value.returnDate, remark: actionForm.value.remark })
      ElMessage.success('归还已提交')
    } else if (actionType.value === 'repair') {
      await operationApi.startRepair(actionForm.value)
      ElMessage.success('送修登记已提交')
    } else {
      if (!actionForm.value.scrapReason || !actionForm.value.assetCondition) { ElMessage.warning('报废原因与设备状况必填'); return }
      await operationApi.applyScrap({ ...actionForm.value, applicant: userStore.profile?.name || '', applyDate: new Date().toISOString().slice(0, 10) })
      ElMessage.success('报废申请已提交')
    }
    actionVisible.value = false
    await loadDetail()
    load()
  } catch (e) { ElMessage.error(e.message || '操作失败') }
}

function openTransfer(row) {
  transferForm.value = {
    assetId: row.id, assetNo: row.assetNo, assetName: row.name,
    model: row.model || '', fromKeeper: row.keeper || '', fromDept: row.dept || '',
    toKeeper: '', toDept: '', transferDate: new Date().toISOString().slice(0, 10), remark: '',
  }
  transferPersonResults.value = []
  transferVisible.value = true
}
async function searchTransferPerson(kw) {
  if (!kw) { transferPersonResults.value = []; return }
  try { transferPersonResults.value = await personApi.search(kw) || [] } catch { transferPersonResults.value = [] }
}
function pickTransferPerson(person) {
  transferForm.value.toKeeper = person.name
  transferForm.value.toPersonId = person.id || null
  transferForm.value.toDept = person.dept || person.orgName || ''
  transferPersonResults.value = []
}
async function submitTransfer() {
  if (!transferForm.value.toKeeper) { ElMessage.warning('请输入新领用人'); return }
  try {
    await operationApi.transfer({
      assetId: transferForm.value.assetId,
      toUser: transferForm.value.toKeeper,
      toPersonId: transferForm.value.toPersonId,
      toDept: transferForm.value.toDept,
      applyDate: transferForm.value.transferDate,
      remark: transferForm.value.remark,
    })
    ElMessage.success('转让已提交')
    transferVisible.value = false
    load()
  } catch (e) { ElMessage.error(e.message || '转让失败') }
}

async function downloadExport() {
  const token = localStorage.getItem('am_token')
  const params = new URLSearchParams()
  const currentFilters = {
    keyword: filters.keyword, status: filters.status, orgId: filters.orgId,
    categoryId: filters.categoryId, dept: filters.dept, orgIds: filters.orgIds,
  }
  Object.entries(currentFilters).forEach(([key, value]) => {
    if (value !== '' && value !== null && value !== undefined) params.set(key, String(value))
  })
  const query = params.toString()
  const url = query ? `${assetApi.exportUrl}?${query}` : assetApi.exportUrl
  const response = await fetch(url, { headers: { Authorization: `Bearer ${token}` } })
  if (!response.ok) { ElMessage.error('导出失败'); return }
  const blob = await response.blob()
  const link = document.createElement('a')
  link.href = URL.createObjectURL(blob)
  const stamp = new Date().toISOString().slice(0, 10)
  link.download = `资产台账_${stamp}.xlsx`
  link.click()
  URL.revokeObjectURL(link.href)
}

function onImport(response) {
  if (response?.code === 0) {
    ElMessage.success(`导入 ${response.data.imported} 条，跳过 ${response.data.skipped} 条`)
    load()
  } else {
    ElMessage.error(response?.message || '导入失败')
  }
}

function categoryName(id) { return categories.value.find(c => String(c.id) === String(id))?.name || '-' }
function orgName(id) { return organizations.value.find(o => String(o.id) === String(id))?.name || '-' }
const isManager = computed(() => ['admin', 'device_manager'].includes(userStore.profile?.role))
const detailIndex = computed(() => (pageData.value.records || []).findIndex(x => String(x.id) === String(detail.value?.id)))
const detailBorrowDate = computed(() => {
  const keeper = detail.value?.keeper || ''
  const matches = transactions.value.filter(t => ['借用', '转让', '维修领用'].includes(t.transactionType)
    && (String(t.toUser || '').includes(keeper) || String(t.fromUser || '').includes(keeper)))
  const latest = matches.sort((a, b) => String(b.handleDate || b.applyDate || '').localeCompare(String(a.handleDate || a.applyDate || '')))[0]
  return latest?.handleDate || latest?.applyDate || detail.value?.registerDate || '-'
})
const actionTitle = computed(() => ({ borrow: '资产借用', return: '资产归还', repair: '设备维修', scrap: '资产报废' }[actionType.value] || '资产操作'))

function statusStyle(status) {
  const configured = statuses.value.find(s => s.name === status)
  if (configured?.colorBg) return { backgroundColor: configured.colorBg, color: configured.colorText || '#fff' }
  const fallback = {
    '在库': ['#cce5ff', '#004085'], '已借出': ['#d4edda', '#155724'],
    '维修中': ['#ffc107', '#000000'], '已报废': ['#dc3545', '#ffffff'], '已处置': ['#6c757d', '#ffffff'],
  }[status] || ['#e2e6ea', '#333333']
  return { backgroundColor: fallback[0], color: fallback[1] }
}
function canTransfer(row) { return row.keeper && row.status === '已借出' }
function canRepair(row) { return !['维修中', '已报废', '已处置'].includes(row.status) }
function canScrap(row) { return !['已报废', '已处置'].includes(row.status) }
function personOf(tx) {
  const t = tx.transactionType
  if (['借用', '转让', '维修领用'].includes(t)) return tx.toUser || '-'
  if (t === '归还') {
    const to = tx.toUser || ''
    return to ? `${tx.fromUser || '-'} → ${to}` : (tx.fromUser || '-')
  }
  if (['送修', '维修'].includes(t)) return tx.fromUser || '-'
  return tx.toUser || tx.fromUser || '-'
}
function deptOf(tx) {
  const t = tx.transactionType
  if (t === '归还') {
    const to = tx.toDept || ''
    return to ? `${tx.fromDept || '-'} → ${to}` : (tx.fromDept || '-')
  }
  return (['借用', '转让', '维修领用'].includes(t) ? tx.toDept : tx.fromDept) || '-'
}
function typeTag(t) {
  return { '借用': 'primary', '归还': 'success', '转让': 'warning', '报废': 'danger', '送修': 'warning', '维修': 'info', '维修入库': 'success' }[t] || 'info'
}

function loadOverview() {
  try {
    reportApi.overview({ orgId: filters.orgId || undefined }).then((data) => { overview.value = data || {} })
  } catch { /* 忽略 */ }
}

onMounted(() => { loadOptions(); load(); loadOverview() })
</script>

<template>
  <div class="am-page">
    <div class="am-page-head">
      <h3>📋 资产台账 <span class="am-title-suffix">{{ titleSuffix }}</span></h3>
      <span class="am-total-badge">资产总数: {{ pageData.total }}</span>
    </div>
    <div class="ledger-kpi-row">
      <div v-for="k in kpiCards" :key="k.label" class="ledger-kpi" :class="`tone-${k.tone}`">
        <div class="ledger-kpi-icon">{{ k.icon }}</div>
        <div class="ledger-kpi-body">
          <div class="ledger-kpi-label">{{ k.label }}</div>
          <div class="ledger-kpi-value">{{ k.value }}</div>
        </div>
      </div>
    </div>
    <div class="am-card">
      <div class="quick-filter">
        <span class="am-muted">🏢 快速筛选:</span>
        <el-button v-for="q in quickOrgs" :key="q.key" size="small"
                   :type="activeQuick === q.key ? 'primary' : 'default'"
                   plain @click="quickFilter(q)">{{ q.name }}</el-button>
      </div>
      <div class="am-toolbar">
        <el-input v-model="filters.keyword" placeholder="编号/名称/品牌" clearable style="width: 200px" @keyup.enter="current = 1; load()" />
        <el-select v-model="filters.categoryId" placeholder="全部分类" clearable filterable style="width: 160px">
          <el-option v-for="c in categories" :key="c.id" :label="c.name" :value="c.id" />
        </el-select>
        <el-select v-model="filters.dept" placeholder="全部部门" clearable style="width: 160px">
          <el-option v-for="d in depts" :key="d" :label="d" :value="d" />
        </el-select>
        <el-select v-model="filters.status" placeholder="全部状态" clearable style="width: 140px">
          <el-option v-for="s in statuses" :key="s.id" :label="s.name" :value="s.name" />
        </el-select>
        <el-button type="primary" @click="current = 1; load()">🔍 搜索</el-button>
        <el-button @click="reset">✕ 清除</el-button>
        <div class="spacer"></div>
        <el-upload :action="assetApi.importUrl" :headers="uploadHeaders" :show-file-list="false" :on-success="onImport" accept=".csv">
          <el-button v-perm="'assets_import'" type="warning">⬆ 导入</el-button>
        </el-upload>
        <el-button v-perm="'assets_export'" type="info" @click="downloadExport">⬇ 导出</el-button>
        <el-button v-perm="'asset_add'" type="success" @click="openCreate">＋ 新增</el-button>
      </div>

      <div v-if="loading" class="am-card"><el-skeleton :rows="5" animated /></div>
      <div v-else-if="!pageData.records.length" class="am-empty">暂无数据</div>
      <div v-else class="am-table-wrap">
        <el-table :data="pageData.records" stripe border class="ledger-table" :row-class-name="({ row }) => row.status === '已报废' || row.status === '已处置' ? 'row-inactive' : ''" @selection-change="v => selectedIds = v.map(x => x.id)">
          <el-table-column type="selection" width="42" />
          <el-table-column type="index" label="序号" width="52" :index="(i) => (current - 1) * size + i + 1" />
          <el-table-column prop="assetNo" label="资产编号" show-overflow-tooltip />
          <el-table-column prop="name" label="资产名称" show-overflow-tooltip />
          <el-table-column label="分类" show-overflow-tooltip><template #default="{ row }">{{ categoryName(row.categoryId) }}</template></el-table-column>
          <el-table-column label="组织" show-overflow-tooltip><template #default="{ row }">{{ orgName(row.orgId) }}</template></el-table-column>
          <el-table-column prop="model" label="型号" show-overflow-tooltip />
          <el-table-column prop="keeper" label="领用人" show-overflow-tooltip />
          <el-table-column label="原值" show-overflow-tooltip><template #default="{ row }">¥{{ Number(row.originalValue || 0).toFixed(2) }}</template></el-table-column>
          <el-table-column label="状态"><template #default="{ row }"><span class="ledger-status" :style="statusStyle(row.status)">{{ row.status || '-' }}</span></template></el-table-column>
          <el-table-column label="操作" width="260" fixed="right">
            <template #default="{ row }">
              <el-button size="small" type="info" @click="openDetail(row)">查看</el-button>
              <el-button v-perm="'asset_edit'" size="small" type="warning" @click="openDetail(row, true)">编辑</el-button>
              <el-button v-if="canTransfer(row)" v-perm="'asset_edit'" size="small" type="primary" @click="openTransfer(row)">转让</el-button>
              <el-button v-if="userStore.profile?.role === 'admin'" size="small" type="danger" @click="remove(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
        <div class="am-pagination">
          <span class="am-muted">共 {{ pageData.total }} 条记录，第 {{ current }}/{{ Math.max(1, Math.ceil(pageData.total / size)) }} 页</span>
          <el-select v-model="size" style="width: 110px" @change="current = 1; load()">
            <el-option :value="12" label="12条/页" /><el-option :value="30" label="30条/页" />
            <el-option :value="50" label="50条/页" /><el-option :value="100" label="100条/页" />
          </el-select>
          <el-button size="small" :disabled="current <= 1" @click="current--; load()">上一页</el-button>
          <el-pagination v-model:current-page="current" :total="pageData.total" :page-size="size"
                         layout="prev, pager, next" background @current-change="load" />
          <el-button size="small" :disabled="current >= Math.max(1, Math.ceil(pageData.total / size))" @click="current++; load()">下一页</el-button>
          <span class="am-muted">跳至</span>
          <el-input-number v-model="jumpPage" :min="1" :max="Math.max(1, Math.ceil(pageData.total / size))"
                           size="small" controls-position="right" style="width: 88px" @keyup.enter="jumpToPage" />
          <el-button size="small" @click="jumpToPage">跳转</el-button>
        </div>
      </div>
    </div>

    <div class="am-quick-links">
      <el-button @click="router.push('/assets/borrow')">🖐 资产借用</el-button>
      <el-button @click="router.push('/assets/return')">↩ 资产归还</el-button>
      <el-button @click="router.push('/assets/scrap')">🗑 资产报废</el-button>
    </div>

    <el-dialog v-model="dialogVisible" title="新增资产" width="760px">
      <el-form :model="form" label-width="100px" :inline="true">
        <el-form-item label="资产编号"><el-input v-model="form.assetNo" style="width: 220px" /></el-form-item>
        <el-form-item label="名称"><el-input v-model="form.name" style="width: 220px" /></el-form-item>
        <el-form-item label="分类"><el-select v-model="form.categoryId" clearable style="width: 220px"><el-option v-for="c in categories" :key="c.id" :label="c.name" :value="c.id" /></el-select></el-form-item>
        <el-form-item label="组织"><el-select v-model="form.orgId" clearable style="width: 220px"><el-option v-for="o in organizations" :key="o.id" :label="o.name" :value="o.id" /></el-select></el-form-item>
        <el-form-item label="品牌"><el-input v-model="form.brand" style="width: 220px" /></el-form-item>
        <el-form-item label="型号"><el-input v-model="form.model" style="width: 220px" /></el-form-item>
        <el-form-item label="规格"><el-input v-model="form.spec" style="width: 220px" /></el-form-item>
        <el-form-item label="序列号"><el-input v-model="form.serialNo" style="width: 220px" /></el-form-item>
        <el-form-item label="购置日期"><el-date-picker v-model="form.purchaseDate" type="date" value-format="YYYY-MM-DD" style="width: 220px" /></el-form-item>
        <el-form-item label="购置金额"><el-input-number v-model="form.purchasePrice" :min="0" :precision="2" style="width: 220px" /></el-form-item>
        <el-form-item label="原值"><el-input-number v-model="form.originalValue" :min="0" :precision="2" style="width: 220px" /></el-form-item>
        <el-form-item label="净值"><el-input-number v-model="form.netValue" :min="0" :precision="2" style="width: 220px" /></el-form-item>
        <el-form-item label="状态"><el-select v-model="form.status" style="width: 220px"><el-option v-for="s in statuses" :key="s.id" :label="s.name" :value="s.name" /></el-select></el-form-item>
        <el-form-item label="领用人"><el-autocomplete v-model="form.keeper" :fetch-suggestions="queryKeeper" @select="pickKeeper" placeholder="输入姓名搜索" style="width: 220px" /></el-form-item>
        <el-form-item label="部门"><el-input v-model="form.dept" style="width: 220px" /></el-form-item>
        <el-form-item label="存放位置"><el-input v-model="form.location" style="width: 220px" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="form.remark" style="width: 460px" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="dialogVisible = false">取消</el-button><el-button type="primary" @click="save">保存</el-button></template>
    </el-dialog>

    <el-dialog v-model="transferVisible" title="资产转让" width="560px">
      <el-form :model="transferForm" label-width="100px">
        <el-form-item label="资产">{{ transferForm.assetNo }} {{ transferForm.assetName }}</el-form-item>
        <el-form-item label="原领用人">{{ transferForm.fromKeeper || '-' }}（{{ transferForm.fromDept || '-' }}）</el-form-item>
        <el-form-item label="新领用人 *">
          <el-input v-model="transferForm.toKeeper" placeholder="输入姓名搜索..." @input="searchTransferPerson" />
          <div v-if="transferPersonResults.length" class="search-dropdown">
            <div v-for="p in transferPersonResults" :key="p.name" @click="pickTransferPerson(p)">{{ p.name }} {{ p.dept || p.orgName || '' }}</div>
          </div>
        </el-form-item>
        <el-form-item label="新部门"><el-input v-model="transferForm.toDept" /></el-form-item>
        <el-form-item label="转让日期"><el-date-picker v-model="transferForm.transferDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="transferForm.remark" type="textarea" :rows="2" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="transferVisible = false">取消</el-button><el-button type="primary" @click="submitTransfer">提交转让</el-button></template>
    </el-dialog>

    <el-drawer v-model="detailVisible" size="min(1100px, 92vw)" :with-header="false">
      <div v-if="detail" class="detail-drawer">
        <div class="drawer-head">
          <div>
            <div class="drawer-title">{{ drawerEdit ? '✏️ 编辑资产' : '📋 资产详情' }}</div>
            <div class="drawer-sub">
              <code>{{ detail.assetNo }}</code>
              <strong>{{ detail.name || '-' }}</strong>
              <span v-if="!drawerEdit" class="ledger-status" :style="statusStyle(detail.status)">{{ detail.status || '-' }}</span>
            </div>
          </div>
          <div class="drawer-head-actions">
            <template v-if="!drawerEdit">
              <el-button v-if="detailIndex > 0" size="small" @click="detailStep(-1)">⬆️ 上一条</el-button>
              <el-button v-if="detailIndex >= 0 && detailIndex < pageData.records.length - 1" size="small" @click="detailStep(1)">⬇️ 下一条</el-button>
              <el-button v-if="isManager" size="small" type="warning" @click="startDrawerEdit">编辑</el-button>
            </template>
            <el-button size="small" @click="closeDrawer">关闭</el-button>
          </div>
        </div>

        <div class="drawer-body">
          <el-skeleton v-if="detailLoading && !drawerEdit" :rows="10" animated />
          <div v-else-if="drawerEdit" class="drawer-edit-form">
            <el-form :model="form" label-width="88px" class="compact-edit-form">
              <div class="drawer-section-title">📋 基本信息</div>
              <el-row :gutter="10">
                <el-col :span="8"><el-form-item label="资产编号"><el-input v-model="form.assetNo" disabled /></el-form-item></el-col>
                <el-col :span="8"><el-form-item label="资产名称"><el-input v-model="form.name" /></el-form-item></el-col>
                <el-col :span="8"><el-form-item label="设备分类"><el-select v-model="form.categoryId" clearable style="width: 100%"><el-option v-for="c in categories" :key="c.id" :label="c.name" :value="c.id" /></el-select></el-form-item></el-col>
                <el-col :span="8"><el-form-item label="所属组织"><el-select v-model="form.orgId" clearable style="width: 100%"><el-option v-for="o in organizations" :key="o.id" :label="o.name" :value="o.id" /></el-select></el-form-item></el-col>
                <el-col :span="8"><el-form-item label="品牌"><el-input v-model="form.brand" /></el-form-item></el-col>
                <el-col :span="8"><el-form-item label="型号"><el-input v-model="form.model" /></el-form-item></el-col>
                <el-col :span="8"><el-form-item label="规格"><el-input v-model="form.spec" /></el-form-item></el-col>
                <el-col :span="8"><el-form-item label="序列号"><el-input v-model="form.serialNo" /></el-form-item></el-col>
                <el-col :span="8"><el-form-item label="登记日期"><el-date-picker v-model="form.registerDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item></el-col>
              </el-row>

              <div class="drawer-section-title">👤 使用信息</div>
              <el-row :gutter="10">
                <el-col :span="8"><el-form-item label="状态"><el-select v-model="form.status" disabled style="width: 100%"><el-option v-for="s in statuses" :key="s.id" :label="s.name" :value="s.name" /></el-select></el-form-item></el-col>
                <el-col :span="8"><el-form-item label="领用人"><el-input v-model="form.keeper" disabled /></el-form-item></el-col>
                <el-col :span="8"><el-form-item label="使用部门"><el-input v-model="form.dept" disabled /></el-form-item></el-col>
                <el-col :span="8"><el-form-item label="存放位置"><el-input v-model="form.location" /></el-form-item></el-col>
                <el-col :span="8"><el-form-item label="固定资产编号"><el-input v-model="form.fixedAssetNumber" /></el-form-item></el-col>
                <el-col :span="8"><el-form-item label="采购批次"><el-input v-model="form.batchNumber" /></el-form-item></el-col>
              </el-row>

              <div class="drawer-section-title">💰 财务信息</div>
              <el-row :gutter="10">
                <el-col :span="8"><el-form-item label="购置日期"><el-date-picker v-model="form.purchaseDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item></el-col>
                <el-col :span="8"><el-form-item label="购置金额"><el-input-number v-model="form.purchasePrice" :min="0" :precision="2" style="width: 100%" /></el-form-item></el-col>
                <el-col :span="8"><el-form-item label="原值"><el-input-number v-model="form.originalValue" :min="0" :precision="2" style="width: 100%" /></el-form-item></el-col>
                <el-col :span="8"><el-form-item label="残值"><el-input-number v-model="form.residualValue" :min="0" :precision="2" style="width: 100%" /></el-form-item></el-col>
                <el-col :span="8"><el-form-item label="净值"><el-input-number v-model="form.netValue" :min="0" :precision="2" style="width: 100%" /></el-form-item></el-col>
                <el-col :span="8"><el-form-item label="折旧月数"><el-input-number v-model="form.depreciationMonths" :min="0" style="width: 100%" /></el-form-item></el-col>
                <el-col :span="24"><el-form-item label="备注"><el-input v-model="form.remark" type="textarea" :rows="2" /></el-form-item></el-col>
              </el-row>
            </el-form>
          </div>
          <div v-else class="detail-sections">
            <div class="drawer-section-title">📋 基本信息</div>
            <el-descriptions class="compact-desc" :column="3" border size="small">
              <el-descriptions-item label="资产编号"><code>{{ detail.assetNo }}</code></el-descriptions-item>
              <el-descriptions-item label="资产名称"><strong>{{ detail.name || '-' }}</strong></el-descriptions-item>
              <el-descriptions-item label="设备分类">{{ categoryName(detail.categoryId) }}</el-descriptions-item>
              <el-descriptions-item label="所属组织">{{ orgName(detail.orgId) }}</el-descriptions-item>
              <el-descriptions-item label="固定资产编号">{{ detail.fixedAssetNumber || '-' }}</el-descriptions-item>
              <el-descriptions-item label="入账日期">{{ detail.registerDate || '-' }}</el-descriptions-item>
              <el-descriptions-item label="采购批次">{{ detail.batchNumber || '-' }}</el-descriptions-item>
              <el-descriptions-item label="保修截止">{{ detail.warrantyEndDate || '-' }}</el-descriptions-item>
              <el-descriptions-item label="品牌">{{ detail.brand || '-' }}</el-descriptions-item>
              <el-descriptions-item label="型号">{{ detail.model || '-' }}</el-descriptions-item>
              <el-descriptions-item label="规格">{{ detail.spec || '-' }}</el-descriptions-item>
              <el-descriptions-item label="序列号">{{ detail.serialNo || '-' }}</el-descriptions-item>
              <el-descriptions-item label="配置参数" :span="3">{{ detail.configParams || '-' }}</el-descriptions-item>
              <el-descriptions-item label="辅助配件" :span="3">{{ detail.accessories || '-' }}</el-descriptions-item>
              <el-descriptions-item label="备注" :span="3">{{ detail.remark || '-' }}</el-descriptions-item>
            </el-descriptions>

            <div class="drawer-section-title">👤 使用信息</div>
            <el-descriptions class="compact-desc" :column="3" border size="small">
              <el-descriptions-item label="状态"><span class="ledger-status" :style="statusStyle(detail.status)">{{ detail.status || '-' }}</span></el-descriptions-item>
              <el-descriptions-item label="使用人">{{ detail.keeper || '-' }}</el-descriptions-item>
              <el-descriptions-item label="领用日期">{{ detailBorrowDate }}</el-descriptions-item>
              <el-descriptions-item label="使用部门">{{ detail.dept || '-' }}</el-descriptions-item>
              <el-descriptions-item label="存放位置">{{ detail.location || '-' }}</el-descriptions-item>
              <el-descriptions-item label="辅助配件">{{ detail.accessories || '-' }}</el-descriptions-item>
            </el-descriptions>

            <div class="drawer-section-title">💰 财务信息</div>
            <el-descriptions class="compact-desc" :column="3" border size="small">
              <el-descriptions-item label="采购金额">¥{{ Number(detail.purchasePrice || 0).toFixed(2) }}</el-descriptions-item>
              <el-descriptions-item label="原值">¥{{ Number(detail.originalValue || 0).toFixed(2) }}</el-descriptions-item>
              <el-descriptions-item label="残值">¥{{ Number(detail.residualValue || 0).toFixed(2) }}</el-descriptions-item>
              <el-descriptions-item label="净值">¥{{ Number(detail.netValue || 0).toFixed(2) }}</el-descriptions-item>
              <el-descriptions-item label="已折旧">¥{{ Number(detail.currentDepreciation || 0).toFixed(2) }}</el-descriptions-item>
              <el-descriptions-item label="折旧方法">{{ detail.depreciationMethod || '平均年限法' }}</el-descriptions-item>
              <el-descriptions-item label="折旧月数">{{ detail.depreciationMonths || 0 }} 个月</el-descriptions-item>
            </el-descriptions>

            <template v-if="detail.isTool === 1">
              <div class="drawer-section-title">🔧 工具信息</div>
              <el-descriptions class="compact-desc" :column="3" border size="small">
                <el-descriptions-item label="使用次数">{{ detail.toolUsageCount ?? '-' }}</el-descriptions-item>
                <el-descriptions-item label="最近维护">{{ detail.toolLastMaintain || '-' }}</el-descriptions-item>
                <el-descriptions-item label="磨损等级">{{ detail.wearLevel || '-' }}</el-descriptions-item>
                <el-descriptions-item label="维护周期">{{ detail.toolMaintenanceCycle ?? '-' }} 天</el-descriptions-item>
              </el-descriptions>
            </template>

            <div class="drawer-section-title">📜 变动记录</div>
            <div v-if="!transactions.length" class="am-empty">暂无变动记录</div>
            <el-table v-else class="compact-table" :data="transactions" stripe border size="small">
              <el-table-column label="日期"><template #default="{ row }">{{ row.handleDate || row.applyDate || '-' }}</template></el-table-column>
              <el-table-column label="类型"><template #default="{ row }"><el-tag :type="typeTag(row.transactionType)" effect="dark" size="small">{{ row.transactionType }}</el-tag></template></el-table-column>
              <el-table-column prop="fromStatus" label="原状态" />
              <el-table-column prop="toStatus" label="新状态" />
              <el-table-column label="相关人员"><template #default="{ row }">{{ personOf(row) }}</template></el-table-column>
              <el-table-column label="所在部门"><template #default="{ row }">{{ deptOf(row) }}</template></el-table-column>
              <el-table-column prop="handler" label="操作人" />
              <el-table-column prop="remark" label="备注" />
            </el-table>

            <div class="drawer-section-title">🔧 维修记录</div>
            <div v-if="!repairs.length" class="am-empty">暂无维修记录</div>
            <el-table v-else class="compact-table" :data="repairs" stripe border size="small">
              <el-table-column prop="repairDate" label="维修日期" />
              <el-table-column prop="repairType" label="维修类型" />
              <el-table-column prop="repairCost" label="维修费用" />
              <el-table-column prop="repairDesc" label="维修描述" />
              <el-table-column prop="handler" label="操作人" />
            </el-table>
          </div>
        </div>

        <div class="drawer-footer">
          <template v-if="drawerEdit">
            <el-button size="small" @click="cancelDrawerEdit">取消修改</el-button>
            <div class="spacer"></div>
            <el-button size="small" type="primary" @click="saveDrawerEdit">保存修改</el-button>
          </template>
          <template v-else>
            <el-tooltip :disabled="detail.status === '在库'" content="仅「在库」资产可借用，已借出不可二次借出" placement="top">
              <span><el-button size="small" :disabled="detail.status !== '在库'" @click="openAction('borrow')">资产借用</el-button></span>
            </el-tooltip>
            <el-tooltip :disabled="detail.status === '已借出'" content="仅「已借出」资产可归还" placement="top">
              <span><el-button size="small" :disabled="detail.status !== '已借出'" @click="openAction('return')">资产归还</el-button></span>
            </el-tooltip>
            <el-tooltip :disabled="canRepair(detail)" content="维修中 / 已报废 / 已处置不可送修" placement="top">
              <span><el-button size="small" :disabled="!canRepair(detail)" @click="openAction('repair')">设备维修</el-button></span>
            </el-tooltip>
            <el-tooltip :disabled="canScrap(detail)" content="已报废 / 已处置不可再次报废" placement="top">
              <span><el-button size="small" :disabled="!canScrap(detail)" @click="openAction('scrap')">资产报废</el-button></span>
            </el-tooltip>
            <el-button v-if="canTransfer(detail)" v-perm="'asset_edit'" size="small" type="primary" @click="detailVisible = false; openTransfer(detail)">转让</el-button>
          </template>
        </div>
      </div>
    </el-drawer>

    <el-dialog v-model="actionVisible" :title="actionTitle" width="560px">
      <el-form :model="actionForm" label-width="100px">
        <template v-if="actionType === 'borrow'">
          <el-form-item label="资产编号"><el-input v-model="actionForm.assetNo" readonly /></el-form-item>
          <el-form-item label="资产名称"><el-input v-model="actionForm.assetName" readonly /></el-form-item>
          <el-form-item label="借用人 *">
            <el-input v-model="actionForm.toUser" placeholder="输入姓名搜索..." @input="searchPerson" />
            <div v-if="personResults.length" class="search-dropdown">
              <div v-for="p in personResults" :key="p.name" @click="pickPerson(p)">{{ p.name }} {{ p.dept || p.orgName || '' }}</div>
            </div>
          </el-form-item>
          <el-form-item label="所属部门"><el-input v-model="actionForm.toDept" /></el-form-item>
          <el-form-item label="借用日期"><el-date-picker v-model="actionForm.borrowDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
          <el-form-item label="备注"><el-input v-model="actionForm.remark" /></el-form-item>
        </template>
        <template v-else-if="actionType === 'return'">
          <el-form-item label="资产编号"><el-input v-model="actionForm.assetNo" readonly /></el-form-item>
          <el-form-item label="当前借用人"><el-input v-model="actionForm.keeper" readonly /></el-form-item>
          <el-form-item label="操作人"><el-input v-model="actionForm.handler" /></el-form-item>
          <el-form-item label="归还日期"><el-date-picker v-model="actionForm.returnDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
          <el-form-item label="备注"><el-input v-model="actionForm.remark" type="textarea" :rows="2" /></el-form-item>
        </template>
        <template v-else-if="actionType === 'repair'">
          <el-form-item label="维修类型"><el-select v-model="actionForm.repairType" style="width: 100%"><el-option v-for="t in ['日常维修','故障维修','预防性维修','大修']" :key="t" :label="t" :value="t" /></el-select></el-form-item>
          <el-form-item label="送修日期"><el-date-picker v-model="actionForm.repairDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
          <el-form-item label="送修方式"><el-select v-model="actionForm.repairMethod" style="width: 100%"><el-option label="送修" value="送修" /><el-option label="维修商自取" value="维修商自取" /></el-select></el-form-item>
          <el-form-item label="维修商"><el-input v-model="actionForm.repairVendor" /></el-form-item>
          <el-form-item label="故障描述"><el-input v-model="actionForm.repairDesc" type="textarea" :rows="3" /></el-form-item>
        </template>
        <template v-else>
          <el-form-item label="资产编号"><el-input v-model="actionForm.assetNo" readonly /></el-form-item>
          <el-form-item label="报废原因 *"><el-input v-model="actionForm.scrapReason" type="textarea" :rows="3" /></el-form-item>
          <el-form-item label="设备状况 *">
            <el-select v-model="actionForm.assetCondition" style="width: 100%">
              <el-option v-for="c in ['轻微磨损-仍可正常使用','中度磨损-需要维修','严重磨损-无法正常使用','完全报废-无法修复','损坏-因事故/故障损坏','过时-已淘汰无法使用']" :key="c" :label="c" :value="c" />
            </el-select>
          </el-form-item>
        </template>
      </el-form>
      <template #footer><el-button @click="actionVisible = false">取消</el-button><el-button type="primary" @click="submitAction">提交</el-button></template>
    </el-dialog>
  </div>
</template>

<style scoped>
.am-page-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px; }
.am-page-head h3 { margin: 0; font-size: 18px; }
.am-title-suffix { font-size: 14px; font-weight: 400; }
.am-total-badge { background: var(--am-brand); color: #fff; border-radius: 12px; padding: 4px 12px; font-size: 14px; }
.ledger-kpi-row { display: grid; grid-template-columns: repeat(4, 1fr); gap: 12px; margin-bottom: 14px; }
.ledger-kpi { display: flex; align-items: center; gap: 12px; padding: 14px 16px; background: var(--am-card); border: 1px solid var(--am-line); border-left: 4px solid var(--am-brand); border-radius: 10px; box-shadow: 0 2px 6px rgba(15,23,42,.05); }
.ledger-kpi.tone-green { border-left-color: #10b981; }
.ledger-kpi.tone-amber { border-left-color: #f59e0b; }
.ledger-kpi.tone-indigo { border-left-color: #6366f1; }
.ledger-kpi-icon { width: 36px; height: 36px; border-radius: 9px; display: flex; align-items: center; justify-content: center; font-size: 16px; background: #eff6ff; color: #2563eb; }
.tone-green .ledger-kpi-icon { background: #ecfdf5; color: #059669; }
.tone-amber .ledger-kpi-icon { background: #fffbeb; color: #d97706; }
.tone-indigo .ledger-kpi-icon { background: #eef2ff; color: #4f46e5; }
.ledger-kpi-label { color: var(--am-muted); font-size: 13px; }
.ledger-kpi-value { font-size: 26px; font-weight: 700; line-height: 1.2; }
.quick-filter { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; margin-bottom: 14px; padding-bottom: 12px; border-bottom: 1px solid var(--am-line); }
.am-pagination { display: flex; align-items: center; justify-content: flex-end; flex-wrap: wrap; gap: 10px; margin-top: 12px; }
.am-quick-links { display: flex; gap: 10px; margin-top: 14px; }
.ledger-status { display: inline-block; padding: 3px 10px; border-radius: 10px; font-size: 12px; line-height: 18px; white-space: nowrap; }
.ledger-table :deep(.el-table__row) { background: var(--am-card); }
.ledger-table :deep(.el-table__row--striped) { background: #f7fafc; }
.ledger-table :deep(.el-table__row:hover > td) { background: #eaf2ff !important; }
.ledger-table :deep(.el-table__row.row-inactive > td) { color: #94a3b8; }
.ledger-table :deep(td.el-table__cell) { border-bottom: 1px solid #d6deea; }
.ledger-table :deep(th.el-table__cell) { border-bottom: 1px solid #cbd5e1; }
.ledger-table :deep(.el-button + .el-button) { margin-left: 4px; }
.ledger-table :deep(.cell) { white-space: nowrap; }
.detail-drawer { height: 100%; display: flex; flex-direction: column; }
.drawer-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 16px; padding: 16px 20px; border-bottom: 1px solid var(--am-line); }
.drawer-title { font-size: 18px; font-weight: 700; }
.drawer-sub { display: flex; align-items: center; gap: 10px; margin-top: 6px; color: var(--am-muted); }
.drawer-head-actions { display: flex; flex-wrap: wrap; gap: 8px; justify-content: flex-end; }
.drawer-body { flex: 1; min-height: 0; overflow: auto; padding: 12px 18px; }
.detail-sections { max-width: 1080px; }
.drawer-section-title { font-size: 13px; font-weight: 700; margin: 12px 0 6px; padding-left: 8px; border-left: 3px solid var(--am-brand); }
.drawer-section-title:first-child { margin-top: 0; }
.compact-desc :deep(.el-descriptions__cell) { padding: 5px 8px; line-height: 18px; }
.compact-desc :deep(.el-descriptions__label) { width: 88px; min-width: 88px; color: var(--am-muted); }
.compact-table :deep(.el-table__cell) { padding: 4px 0; }
.compact-table :deep(.cell) { padding: 0 8px; white-space: nowrap; }
.compact-edit-form :deep(.el-form-item) { margin-bottom: 10px; }
.compact-edit-form :deep(.el-form-item__label) { color: var(--am-muted); }
.drawer-footer { display: flex; gap: 8px; flex-wrap: wrap; padding: 10px 18px; border-top: 1px solid var(--am-line); background: var(--am-card); }
.drawer-footer .spacer { flex: 1; }
.search-dropdown { border: 1px solid var(--am-line); border-radius: 4px; max-height: 150px; overflow: auto; background: var(--am-card); }
.search-dropdown div { padding: 5px 10px; cursor: pointer; }
.search-dropdown div:hover { background: var(--am-bg); }
</style>
