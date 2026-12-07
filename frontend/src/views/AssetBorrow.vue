<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { operationApi, publicApi, genericApi, personApi } from '../api'

const router = useRouter()
const assetNo = ref('')
const searchResults = ref([])
const selected = ref([])
const allChecked = ref(false)
const persons = ref([])
const showConfirm = ref(false)
const form = ref({ toUser: '', toDept: '', borrowDate: new Date().toISOString().slice(0, 10), remark: '', quantity: 1 })
const categories = ref([])
const orgs = ref([])

async function loadOptions() {
  try {
    const [c, o] = await Promise.all([genericApi.list('asset-categories'), genericApi.list('organizations')])
    categories.value = c || []; orgs.value = o || []
  } catch { /* 忽略 */ }
}
function categoryName(id) { return categories.value.find(x => String(x.id) === String(id))?.name || '-' }
function orgName(id) { return orgs.value.find(x => String(x.id) === String(id))?.name || '-' }

async function addBarcode() {
  if (!assetNo.value.trim()) return
  try {
    const data = await publicApi.search(assetNo.value.trim())
    const found = (data.assets || []).find(a => a.assetNo === assetNo.value.trim() || a.assetNo?.includes(assetNo.value.trim()))
    if (!found) { ElMessage.warning('未找到该资产'); return }
    if (found.status !== '在库') { ElMessage.warning(`当前状态为 ${found.status}，不可借用`); return }
    if (!selected.value.some(x => x.id === found.id)) selected.value.push({ ...found, quantity: 1, checked: true })
    assetNo.value = ''
    searchResults.value = []
  } catch { ElMessage.error('查询失败') }
}

async function searchAssetOptions() {
  if (!assetNo.value.trim()) { searchResults.value = []; return }
  try { searchResults.value = (await publicApi.search(assetNo.value.trim())).assets || [] } catch { searchResults.value = [] }
}
function pickAsset(row) {
  if (row.status !== '在库') { ElMessage.warning(`当前状态为 ${row.status}，不可借用`); return }
  if (!selected.value.some(x => x.id === row.id)) selected.value.push({ ...row, quantity: 1, checked: true })
  assetNo.value = ''; searchResults.value = []
}
function toggleAll() { selected.value.forEach(r => { r.checked = allChecked.value }) }

async function searchPerson(kw) {
  if (!kw) { persons.value = []; return }
  try { persons.value = await personApi.search(kw) || [] } catch { persons.value = [] }
}
function pickPerson(p) { form.value.toUser = p.name; form.value.toPersonId = p.id || null; form.value.toDept = p.dept || p.orgName || ''; persons.value = [] }

function openConfirm() {
  if (!selected.value.filter(r => r.checked).length) { ElMessage.warning('请先勾选资产'); return }
  showConfirm.value = true
}
async function confirmBorrow() {
  const rows = selected.value.filter(r => r.checked)
  if (!form.value.toUser) { ElMessage.warning('请输入借用人'); return }
  await ElMessageBox.confirm(`确认借用 ${rows.length} 项资产？`, '提示', { type: 'warning' })
  let ok = 0
  for (const row of rows) {
    try {
      await operationApi.borrow({ assetId: row.id, toUser: form.value.toUser, toPersonId: form.value.toPersonId, toDept: form.value.toDept, applyDate: form.value.borrowDate, remark: form.value.remark, quantity: form.value.quantity })
      ok++
    } catch (e) { ElMessage.error(`${row.assetNo}：${e.message || '借用失败'}`) }
  }
  ElMessage.success(`完成 ${ok} 项`)
  showConfirm.value = false
  selected.value = []
}

loadOptions()
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <div class="am-toolbar">
        <div class="am-card-title">📤 资产借用</div><div class="spacer"></div>
        <el-button @click="router.push('/assets')">← 返回列表</el-button>
      </div>
      <div class="am-toolbar">
        <el-input v-model="assetNo" placeholder="扫描或输入资产编号后按回车" style="width: 320px" autofocus @keyup.enter="addBarcode" @input="searchAssetOptions" />
        <el-button @click="addBarcode">添加</el-button>
        <div class="spacer"></div>
        <span class="am-muted">仅「在库」资产可借用</span>
      </div>
      <div v-if="searchResults.length && !selected.length" class="search-dropdown">
        <div v-for="r in searchResults" :key="r.id" @click="pickAsset(r)">{{ r.assetNo }} {{ r.name }}（{{ r.status }}）</div>
      </div>
    </div>

    <div class="am-card">
      <div class="am-toolbar">
        <el-checkbox v-model="allChecked" @change="toggleAll">全选</el-checkbox>
        <div class="spacer"></div>
        <el-button @click="selected = []">清空列表</el-button>
        <el-button v-perm="'asset_borrow'" type="primary" :disabled="!selected.length" @click="openConfirm">确认借用 ({{ selected.filter(r => r.checked).length }})</el-button>
      </div>
      <el-table :data="selected" stripe border>
        <el-table-column width="46"><template #default="{ row }"><el-checkbox v-model="row.checked" /></template></el-table-column>
        <el-table-column prop="assetNo" label="资产编号" />
        <el-table-column prop="name" label="资产名称" />
        <el-table-column label="分类"><template #default="{ row }">{{ categoryName(row.categoryId) }}</template></el-table-column>
        <el-table-column prop="model" label="型号" />
        <el-table-column label="组织"><template #default="{ row }">{{ orgName(row.orgId) }}</template></el-table-column>
        <el-table-column label="原值"><template #default="{ row }">¥{{ Number(row.originalValue || 0).toFixed(2) }}</template></el-table-column>
        <el-table-column prop="status" label="状态" />
        <el-table-column label="数量" width="110"><template #default="{ row }"><el-input-number v-model="row.quantity" :min="1" size="small" /></template></el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="showConfirm" title="确认借用" width="560px">
      <el-form :model="form" label-width="100px">
        <el-form-item label="借用人 *">
          <el-input v-model="form.toUser" placeholder="输入姓名搜索..." @input="searchPerson" />
          <div v-if="persons.length" class="search-dropdown"><div v-for="p in persons" :key="p.name" @click="pickPerson(p)">{{ p.name }} {{ p.dept || p.orgName || '' }}</div></div>
        </el-form-item>
        <el-form-item label="所属部门"><el-input v-model="form.toDept" placeholder="选中借用人后自动带出" /></el-form-item>
        <el-form-item label="借用日期"><el-date-picker v-model="form.borrowDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="form.remark" type="textarea" :rows="2" placeholder="可选填写备注" /></el-form-item>
        <el-form-item label="数量"><el-input-number v-model="form.quantity" :min="1" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="showConfirm = false">取消</el-button><el-button type="primary" @click="confirmBorrow">确认借用</el-button></template>
    </el-dialog>
  </div>
</template>

<style scoped>
.search-dropdown { border: 1px solid var(--am-line); border-radius: 4px; max-height: 180px; overflow: auto; background: var(--am-card); }
.search-dropdown div { padding: 6px 10px; cursor: pointer; }
.search-dropdown div:hover { background: var(--am-bg-hover); }
</style>
