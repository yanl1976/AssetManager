<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { assetApi, genericApi, operationApi, organizationApi } from '../api'
import { useUserStore } from '../store/user'

const router = useRouter()
const userStore = useUserStore()
const filters = reactive({ keyword: '', status: '', orgId: null, orgIds: '', categoryId: null, dept: '' })
const pageData = ref({ records: [], total: 0 })
const loading = ref(false)
const current = ref(1)
const size = ref(12)
const selectedIds = ref([])

const dialogVisible = ref(false)
const editing = ref(false)
const form = ref({})
const detailVisible = ref(false)
const detail = ref(null)
const transactions = ref([])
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
  } catch {
    pageData.value = { records: [], total: 0 }
  } finally {
    loading.value = false
  }
}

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

function openCreate() {
  editing.value = false
  form.value = { status: '在库', quantity: 1 }
  dialogVisible.value = true
}

async function openEdit(row) {
  editing.value = true
  form.value = { ...row }
  dialogVisible.value = true
}

async function save() {
  if (!form.value.assetNo || !form.value.name) {
    ElMessage.warning('资产编号与名称必填')
    return
  }
  try {
    if (editing.value) await assetApi.update(form.value.id, form.value)
    else await assetApi.create(form.value)
    ElMessage.success('保存成功')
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

async function openDetail(row) {
  router.push(`/assets/view/${row.id}`)
}

function openTransfer(row) {
  transferForm.value = {
    assetId: row.id, assetNo: row.assetNo, assetName: row.name,
    model: row.model || '', fromKeeper: row.keeper || '', fromDept: row.dept || '',
    toKeeper: '', toDept: '', transferDate: new Date().toISOString().slice(0, 10), remark: '',
  }
  transferVisible.value = true
}
async function submitTransfer() {
  if (!transferForm.value.toKeeper) { ElMessage.warning('请输入新领用人'); return }
  try {
    await operationApi.transfer({
      assetId: transferForm.value.assetId,
      toUser: transferForm.value.toKeeper,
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
  const response = await fetch(assetApi.exportUrl, { headers: { Authorization: `Bearer ${token}` } })
  if (!response.ok) { ElMessage.error('导出失败'); return }
  const blob = await response.blob()
  const link = document.createElement('a')
  link.href = URL.createObjectURL(blob)
  link.download = '资产台账.csv'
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

function categoryName(id) { return categories.value.find(c => c.id === id)?.name || '-' }
function orgName(id) { return organizations.value.find(o => o.id === id)?.name || '-' }
function statusType(s) {
  return { '在库': 'success', '已借出': 'warning', '在用': 'warning', '已报废': 'info', '维修中': 'danger' }[s] || 'info'
}
function canTransfer(row) { return row.keeper && ['已借出', '在用'].includes(row.status) }

onMounted(() => { loadOptions(); load() })
</script>

<template>
  <div class="am-page">
    <div class="am-page-head">
      <h3>📋 资产台账 <span class="am-title-suffix">{{ titleSuffix }}</span></h3>
      <span class="am-total-badge">资产总数: {{ pageData.total }}</span>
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
        <el-table :data="pageData.records" stripe border @selection-change="v => selectedIds = v.map(x => x.id)">
          <el-table-column type="selection" width="46" />
          <el-table-column type="index" label="序号" width="60" :index="(i) => (current - 1) * size + i + 1" />
          <el-table-column prop="assetNo" label="资产编号" min-width="130" />
          <el-table-column prop="name" label="资产名称" min-width="140" />
          <el-table-column label="分类" min-width="110"><template #default="{ row }">{{ categoryName(row.categoryId) }}</template></el-table-column>
          <el-table-column label="组织" min-width="130"><template #default="{ row }">{{ orgName(row.orgId) }}</template></el-table-column>
          <el-table-column prop="model" label="型号" min-width="110" />
          <el-table-column prop="keeper" label="领用人" min-width="100" />
          <el-table-column label="原值" width="110"><template #default="{ row }">¥{{ Number(row.originalValue || 0).toFixed(2) }}</template></el-table-column>
          <el-table-column label="状态" width="100"><template #default="{ row }"><el-tag :type="statusType(row.status)" effect="dark">{{ row.status || '-' }}</el-tag></template></el-table-column>
          <el-table-column label="操作" width="300" fixed="right">
            <template #default="{ row }">
              <el-button size="small" type="info" @click="openDetail(row)">查看</el-button>
              <el-button v-perm="'asset_edit'" size="small" type="warning" @click="openEdit(row)">编辑</el-button>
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
          <el-pagination v-model:current-page="current" :total="pageData.total" :page-size="size"
                         layout="prev, pager, next" @change="load" />
        </div>
      </div>
    </div>

    <div class="am-quick-links">
      <el-button @click="router.push('/assets/borrow')">🖐 资产借用</el-button>
      <el-button @click="router.push('/assets/return')">↩ 资产归还</el-button>
      <el-button @click="router.push('/assets/scrap')">🗑 资产报废</el-button>
    </div>

    <el-dialog v-model="dialogVisible" :title="editing ? '编辑资产' : '新增资产'" width="760px">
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
        <el-form-item label="领用人"><el-input v-model="form.keeper" style="width: 220px" /></el-form-item>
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
        <el-form-item label="新领用人"><el-input v-model="transferForm.toKeeper" /></el-form-item>
        <el-form-item label="新部门"><el-input v-model="transferForm.toDept" /></el-form-item>
        <el-form-item label="转让日期"><el-date-picker v-model="transferForm.transferDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="transferForm.remark" type="textarea" :rows="2" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="transferVisible = false">取消</el-button><el-button type="primary" @click="submitTransfer">提交转让</el-button></template>
    </el-dialog>
  </div>
</template>

<style scoped>
.am-page-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px; }
.am-page-head h3 { margin: 0; font-size: 18px; }
.am-title-suffix { font-size: 14px; font-weight: 400; }
.am-total-badge { background: var(--am-brand); color: #fff; border-radius: 12px; padding: 4px 12px; font-size: 14px; }
.quick-filter { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; margin-bottom: 14px; padding-bottom: 12px; border-bottom: 1px solid var(--am-line); }
.am-pagination { display: flex; align-items: center; justify-content: flex-end; gap: 12px; margin-top: 12px; }
.am-quick-links { display: flex; gap: 10px; margin-top: 14px; }
</style>
