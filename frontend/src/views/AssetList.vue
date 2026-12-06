<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { assetApi, genericApi, operationApi } from '../api'

const filters = reactive({ keyword: '', status: '', orgId: null, categoryId: null })
const pageData = ref({ records: [], total: 0 })
const loading = ref(false)
const current = ref(1)
const size = ref(12)

const dialogVisible = ref(false)
const editing = ref(false)
const form = ref({})
const detailVisible = ref(false)
const detail = ref(null)
const transactions = ref([])
const uploadHeaders = computed(() => ({ Authorization: `Bearer ${localStorage.getItem('am_token') || ''}` }))
const statuses = ref([])
const organizations = ref([])
const categories = ref([])

async function load() {
  loading.value = true
  try {
    pageData.value = await assetApi.page({ current: current.value, size: size.value, ...filters })
  } catch {
    pageData.value = { records: [], total: 0 }
  } finally {
    loading.value = false
  }
}

async function loadOptions() {
  try {
    const [s, o, c] = await Promise.all([
      genericApi.list('asset-statuses'), genericApi.list('organizations'), genericApi.list('asset-categories'),
    ])
    statuses.value = s || []
    organizations.value = o || []
    categories.value = c || []
  } catch { /* 已在请求层提示 */ }
}

function reset() {
  Object.assign(filters, { keyword: '', status: '', orgId: null, categoryId: null })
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
  detail.value = { ...row }
  transactions.value = []
  detailVisible.value = true
  try {
    transactions.value = await operationApi.transactions({ assetId: row.id })
  } catch { /* 已在请求层提示 */ }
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

onMounted(() => { loadOptions(); load() })
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <div class="am-toolbar">
        <el-input v-model="filters.keyword" placeholder="资产编号 / 名称 / 保管人" clearable style="width: 240px" @keyup.enter="current = 1; load()" />
        <el-select v-model="filters.status" placeholder="全部状态" clearable style="width: 140px">
          <el-option v-for="s in statuses" :key="s.id" :label="s.name" :value="s.name" />
        </el-select>
        <el-select v-model="filters.orgId" placeholder="全部组织" clearable filterable style="width: 180px">
          <el-option v-for="o in organizations" :key="o.id" :label="o.name" :value="o.id" />
        </el-select>
        <el-select v-model="filters.categoryId" placeholder="全部分类" clearable filterable style="width: 180px">
          <el-option v-for="c in categories" :key="c.id" :label="c.name" :value="c.id" />
        </el-select>
        <el-button type="primary" @click="current = 1; load()">查询</el-button>
        <el-button @click="reset">重置</el-button>
        <div class="spacer"></div>
        <el-upload :action="assetApi.importUrl" :headers="uploadHeaders" :show-file-list="false" :on-success="onImport" accept=".csv">
          <el-button v-perm="'assets_import'">导入 CSV</el-button>
        </el-upload>
        <el-button v-perm="'assets_export'" @click="downloadExport">导出 CSV</el-button>
        <el-button v-perm="'asset_add'" type="primary" @click="openCreate">新增资产</el-button>
      </div>

      <div v-if="loading" class="am-card"><el-skeleton :rows="5" animated /></div>
      <div v-else-if="!pageData.records.length" class="am-empty">暂无符合条件的资产</div>
      <div v-else class="am-table-wrap">
        <el-table :data="pageData.records" stripe border>
          <el-table-column prop="assetNo" label="资产编号" min-width="150" />
          <el-table-column prop="name" label="名称" min-width="140" />
          <el-table-column label="分类" min-width="120">
            <template #default="{ row }">{{ categories.find(c => c.id === row.categoryId)?.name || '未分类' }}</template>
          </el-table-column>
          <el-table-column label="所属组织" min-width="130">
            <template #default="{ row }">{{ organizations.find(o => o.id === row.orgId)?.name || '-' }}</template>
          </el-table-column>
          <el-table-column prop="keeper" label="保管人" min-width="110" />
          <el-table-column label="状态" width="110">
            <template #default="{ row }">
              <el-tag :type="row.status === '在库' ? 'success' : row.status === '已借出' ? 'warning' : 'info'">{{ row.status || '待完善' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="180" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="openDetail(row)">详情</el-button>
              <el-button v-perm="'asset_edit'" link type="primary" @click="openEdit(row)">编辑</el-button>
              <el-button v-perm="'asset_edit'" link type="danger" @click="remove(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
        <el-pagination
          v-model:current-page="current" v-model:page-size="size" :total="pageData.total"
          layout="total, sizes, prev, pager, next" :page-sizes="[12, 20, 50]" @change="load"
          style="justify-content: flex-end; margin-top: 12px" />
      </div>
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
        <el-form-item label="保管人"><el-input v-model="form.keeper" style="width: 220px" /></el-form-item>
        <el-form-item label="部门"><el-input v-model="form.dept" style="width: 220px" /></el-form-item>
        <el-form-item label="存放位置"><el-input v-model="form.location" style="width: 220px" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="form.remark" style="width: 460px" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="dialogVisible = false">取消</el-button><el-button type="primary" @click="save">保存</el-button></template>
    </el-dialog>

    <el-drawer v-model="detailVisible" title="资产详情" size="560px">
      <template v-if="detail">
        <el-descriptions :column="2" border>
          <el-descriptions-item label="资产编号">{{ detail.assetNo }}</el-descriptions-item>
          <el-descriptions-item label="名称">{{ detail.name }}</el-descriptions-item>
          <el-descriptions-item label="品牌/型号">{{ detail.brand }} {{ detail.model }}</el-descriptions-item>
          <el-descriptions-item label="规格">{{ detail.spec || '-' }}</el-descriptions-item>
          <el-descriptions-item label="状态">{{ detail.status }}</el-descriptions-item>
          <el-descriptions-item label="保管人">{{ detail.keeper || '-' }}</el-descriptions-item>
          <el-descriptions-item label="购置日期">{{ detail.purchaseDate || '-' }}</el-descriptions-item>
          <el-descriptions-item label="购置金额">{{ detail.purchasePrice ?? '-' }}</el-descriptions-item>
          <el-descriptions-item label="存放位置">{{ detail.location || '-' }}</el-descriptions-item>
          <el-descriptions-item label="条码">{{ detail.barcode || detail.qrCode || '-' }}</el-descriptions-item>
        </el-descriptions>
        <div class="am-card-title" style="margin-top: 20px">流转记录</div>
        <el-table :data="transactions" size="small" border v-if="transactions.length">
          <el-table-column prop="transactionType" label="类型" width="100" />
          <el-table-column prop="fromStatus" label="前状态" />
          <el-table-column prop="toStatus" label="后状态" />
          <el-table-column prop="handler" label="经办人" />
          <el-table-column prop="applyDate" label="日期" />
        </el-table>
        <div v-else class="am-empty">暂无流转记录</div>
      </template>
    </el-drawer>
  </div>
</template>
