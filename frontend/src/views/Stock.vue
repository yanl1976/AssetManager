<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { genericApi, stockApi, publicApi, personApi } from '../api'
import OrgFilter from '../components/OrgFilter.vue'

const tab = ref('list')
const keyword = ref('')
const orgId = ref(null)
const items = ref([])
const warnings = ref([])
const records = ref([])
const inForm = ref({ itemId: null, itemKeyword: '', quantity: 1, price: 0, remark: '' })
const outForm = ref({ userKeyword: '', personId: null, personName: '', itemKeyword: '', selectedItems: [], remark: '' })
const itemOptions = ref([])
const personOptions = ref([])
const categories = ref([])
const loading = ref(false)
const formVisible = ref(false)
const moveVisible = ref(false)
const editing = ref(false)
const form = ref({})
const moveForm = ref({})
const printVisible = ref(false)
const printRecord = ref({})
const categoryVisible = ref(false)
const categoryFormVisible = ref(false)
const categoryForm = ref({})
const categoryEditing = ref(false)
const checkVisible = ref(false)
const checkCategory = ref(null)
const checkRows = ref([])
const checkStep = ref(1)
const checkStats = ref({ total: 0, amount: 0, low: 0, kinds: 0 })

const stats = computed(() => {
  const totalQty = items.value.reduce((s, i) => s + (Number(i.quantity) || 0), 0)
  const totalAmount = items.value.reduce((s, i) => s + (Number(i.quantity) || 0) * (Number(i.unitPrice) || 0), 0)
  const low = items.value.filter(i => i.minStock != null && (Number(i.quantity) || 0) <= Number(i.minStock)).length
  return { totalQty, totalAmount, low, kinds: items.value.length }
})

async function load() {
  loading.value = true
  try {
    const [i, w, r] = await Promise.all([
      stockApi.items({ keyword: keyword.value, orgId: orgId.value || undefined }),
      stockApi.warnings(),
      stockApi.records({}),
    ])
    items.value = i || []
    warnings.value = w || []
    records.value = r || []
  } catch { items.value = []; warnings.value = []; records.value = [] } finally { loading.value = false }
}

async function loadCategories() {
  try { categories.value = await genericApi.list('stock-categories') || [] } catch { /* 已在请求层提示 */ }
}

function openCreate() { editing.value = false; form.value = { unit: '个', quantity: 0, minStock: 0 }; formVisible.value = true }
function openEdit(row) { editing.value = true; form.value = { ...row }; formVisible.value = true }
function openMove(row) { moveForm.value = { itemId: row.id, recordType: '入库', quantity: 1, handleDate: '' }; moveVisible.value = true }

async function save() {
  if (!form.value.name) { ElMessage.warning('名称必填'); return }
  try {
    if (editing.value) await stockApi.updateItem(form.value.id, form.value)
    else await stockApi.createItem(form.value)
    ElMessage.success('保存成功')
    formVisible.value = false
    load()
  } catch (error) { ElMessage.error(error.message || '保存失败') }
}

async function move() {
  try {
    await stockApi.move(moveForm.value)
    ElMessage.success('出入库登记成功')
    moveVisible.value = false
    load()
  } catch (error) { ElMessage.error(error.message || '登记失败') }
}

async function remove(row) {
  await ElMessageBox.confirm(`确认删除物资 ${row.name}？`, '提示', { type: 'warning' })
  await stockApi.deleteItem(row.id)
  ElMessage.success('已删除')
  load()
}

function categoryName(id) { return categories.value.find(c => c.id === id)?.name || '-' }

function itemName(id) { return items.value.find(i => i.id === id)?.name || String(id || '-') }

function openPrint(row) {
  printRecord.value = { ...row, itemName: itemName(row.itemId) }
  printVisible.value = true
}

function printSheet() {
  window.print()
}

async function searchInItem() {
  if (!inForm.value.itemKeyword) { itemOptions.value = []; return }
  try { itemOptions.value = (await publicApi.search(inForm.value.itemKeyword)).assets || [] } catch { itemOptions.value = [] }
}
function pickInItem(row) { inForm.value.itemId = row.id; inForm.value.itemKeyword = row.name; itemOptions.value = [] }
async function submitIn() {
  if (!inForm.value.itemId) { ElMessage.warning('请先搜索选择物资'); return }
  try {
    await stockApi.move({ itemId: inForm.value.itemId, recordType: '入库', quantity: inForm.value.quantity, price: inForm.value.price, remark: inForm.value.remark, handler: 'admin' })
    ElMessage.success('入库成功'); inForm.value = { itemId: null, itemKeyword: '', quantity: 1, price: 0, remark: '' }; load()
  } catch (e) { ElMessage.error(e.message || '入库失败') }
}
async function searchOutUser() {
  if (!outForm.value.userKeyword) { personOptions.value = []; return }
  try { personOptions.value = await personApi.search(outForm.value.userKeyword) || [] } catch { personOptions.value = [] }
}
function pickOutUser(p) { outForm.value.personName = p.name; outForm.value.personId = p.id; outForm.value.userKeyword = ''; personOptions.value = [] }
async function searchOutItem() {
  if (!outForm.value.itemKeyword) { itemOptions.value = []; return }
  try { itemOptions.value = items.value.filter(i => (i.name || '').includes(outForm.value.itemKeyword) || (i.itemNo || '').includes(outForm.value.itemKeyword)) } catch { itemOptions.value = [] }
}
function pickOutItem(row) {
  if (!outForm.value.selectedItems.some(x => x.id === row.id)) outForm.value.selectedItems.push({ ...row, quantity: 1 })
  outForm.value.itemKeyword = ''; itemOptions.value = []
}
async function submitOut() {
  if (!outForm.value.personName) { ElMessage.warning('请输入领用人'); return }
  if (!outForm.value.selectedItems.length) { ElMessage.warning('请选择物资'); return }
  let ok = 0
  for (const item of outForm.value.selectedItems) {
    try {
      await stockApi.move({ itemId: item.id, recordType: '出库', quantity: item.quantity, handler: outForm.value.personName, remark: outForm.value.remark })
      ok++
    } catch (e) { ElMessage.error(`${item.name}：${e.message || '出库失败'}`) }
  }
  ElMessage.success(`出库 ${ok} 项`)
  outForm.value = { userKeyword: '', personId: null, personName: '', itemKeyword: '', selectedItems: [], remark: '' }
  load()
}

function openCategoryCreate() { categoryEditing.value = false; categoryForm.value = {}; categoryFormVisible.value = true }
function openCategoryEdit(row) { categoryEditing.value = true; categoryForm.value = { ...row }; categoryFormVisible.value = true }
async function saveCategory() {
  if (!categoryForm.value.name) { ElMessage.warning('分类名称必填'); return }
  try {
    if (categoryEditing.value) await genericApi.update('stock-categories', categoryForm.value.id, categoryForm.value)
    else await genericApi.create('stock-categories', categoryForm.value)
    ElMessage.success('已保存')
    categoryFormVisible.value = false
    await loadCategories()
  } catch (e) { ElMessage.error(e.message || '保存失败') }
}
async function removeCategory(row) {
  await ElMessageBox.confirm(`确认删除分类 ${row.name}？`, '提示', { type: 'warning' })
  try { await genericApi.remove('stock-categories', row.id); ElMessage.success('已删除'); await loadCategories() }
  catch (e) { ElMessage.error(e.message || '删除失败') }
}

function startCheck() {
  const list = checkCategory.value
    ? items.value.filter(i => String(i.categoryId) === String(checkCategory.value))
    : items.value
  if (!list.length) { ElMessage.warning('所选分类暂无物资'); return }
  checkRows.value = list.map(i => ({ id: i.id, itemNo: i.itemNo, name: i.name, categoryName: categoryName(i.categoryId), unit: i.unit, quantity: i.quantity || 0, actual: i.quantity || 0 }))
  checkStep.value = 1
  checkVisible.value = true
}
function checkDiff(row) { return (Number(row.actual) || 0) - (Number(row.quantity) || 0) }
function checkTagType(d) { return d === 0 ? 'success' : d > 0 ? 'warning' : 'danger' }
function checkTagText(d) { return d === 0 ? '正常' : d > 0 ? '盘盈' : '盘亏' }
function submitCheck() {
  checkStats.value = {
    total: checkRows.value.length,
    amount: checkRows.value.reduce((s, r) => s + Math.abs(checkDiff(r)), 0),
    low: checkRows.value.filter(r => checkDiff(r) !== 0).length,
    kinds: checkRows.value.length,
  }
  checkStep.value = 2
}
function exportCheck() {
  const header = ['序号', '物资编号', '物资名称', '分类', '单位', '账面数量', '实盘数量', '差异', '状态']
  const lines = [header.join(',')]
  checkRows.value.forEach((r, i) => {
    const d = checkDiff(r)
    lines.push([i + 1, r.itemNo, r.name, r.categoryName, r.unit, r.quantity, r.actual, d, d === 0 ? '正常' : (d > 0 ? '盘盈' : '盘亏')].join(','))
  })
  const blob = new Blob(['\ufeff' + lines.join('\n')], { type: 'text/csv;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = `库存盘点_${new Date().toISOString().slice(0, 10)}.csv`
  a.click()
  URL.revokeObjectURL(url)
}

onMounted(() => { load(); loadCategories() })
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <div class="am-toolbar">
        <div class="am-card-title">📦 物资管理</div>
        <div class="spacer"></div>
        <el-button @click="categoryVisible = true">分类管理</el-button>
      </div>
      <div class="main-tabs">
        <el-button v-for="t in [{v:'in',l:'📥 入库'},{v:'out',l:'📤 出库'},{v:'list',l:'📊 库存'},{v:'records',l:'📜 记录'}]" :key="t.v"
                   :type="tab === t.v ? 'primary' : 'default'" @click="tab = t.v">{{ t.l }}</el-button>
      </div>

      <template v-if="tab === 'in'">
        <el-form :model="inForm" label-width="100px" :inline="true">
          <el-form-item label="搜索物资 *">
            <el-input v-model="inForm.itemKeyword" placeholder="输入物资名称或编号搜索" style="width: 240px" @input="searchInItem" />
            <div v-if="itemOptions.length" class="search-dropdown"><div v-for="o in itemOptions" :key="o.id" @click="pickInItem(o)">{{ o.name }}（{{ o.assetNo || o.itemNo }}）</div></div>
          </el-form-item>
          <el-form-item label="选择物资"><el-select v-model="inForm.itemId" placeholder="请先搜索选择物资" style="width: 240px"><el-option v-for="i in items" :key="i.id" :label="i.name" :value="i.id" /></el-select></el-form-item>
          <el-form-item label="入库数量 *"><el-input-number v-model="inForm.quantity" :min="1" /></el-form-item>
          <el-form-item label="单价(元)"><el-input-number v-model="inForm.price" :min="0" :precision="2" /></el-form-item>
          <el-form-item label="备注"><el-input v-model="inForm.remark" placeholder="可选" style="width: 200px" /></el-form-item>
          <el-form-item><el-button v-perm="'stock_in'" type="primary" @click="submitIn">确认入库</el-button></el-form-item>
        </el-form>
      </template>

      <template v-else-if="tab === 'out'">
        <el-form :model="outForm" label-width="100px" :inline="true">
          <el-form-item label="领用人 *">
            <el-input v-model="outForm.userKeyword" placeholder="输入姓名搜索" style="width: 200px" @input="searchOutUser" />
            <div v-if="personOptions.length" class="search-dropdown"><div v-for="p in personOptions" :key="p.name" @click="pickOutUser(p)">{{ p.name }} {{ p.dept || '' }}</div></div>
            <el-tag v-if="outForm.personName" type="success">{{ outForm.personName }}</el-tag>
          </el-form-item>
          <el-form-item label="搜索物资">
            <el-input v-model="outForm.itemKeyword" placeholder="输入物资名称或编号搜索" style="width: 240px" @input="searchOutItem" />
            <div v-if="itemOptions.length" class="search-dropdown"><div v-for="o in itemOptions" :key="o.id" @click="pickOutItem(o)">{{ o.name }}</div></div>
          </el-form-item>
          <el-form-item label="备注"><el-input v-model="outForm.remark" placeholder="可选" style="width: 200px" /></el-form-item>
          <el-form-item><el-button v-perm="'stock_out'" type="primary" @click="submitOut">确认出库</el-button></el-form-item>
        </el-form>
        <el-table :data="outForm.selectedItems" stripe border size="small">
          <el-table-column prop="name" label="物资名称" />
          <el-table-column prop="itemNo" label="编号" />
          <el-table-column label="数量" width="130"><template #default="{ row }"><el-input-number v-model="row.quantity" :min="1" size="small" /></template></el-table-column>
        </el-table>
      </template>

      <template v-else-if="tab === 'list'">
        <div class="am-toolbar">
          <el-input v-model="keyword" placeholder="编号 / 名称" clearable style="width: 220px" @keyup.enter="load" />
          <OrgFilter v-model="orgId" width="180px" @change="load" />
          <el-button @click="load">查询</el-button>
          <div class="spacer"></div>
          <el-button @click="startCheck">物资盘点</el-button>
          <el-button v-perm="'stock_in'" type="primary" @click="openCreate">新增物资</el-button>
        </div>
        <div class="stat-row">
          <div class="stat-card"><div class="stat-label">物资种类(total_items)</div><div class="stat-value">{{ stats.kinds }}</div></div>
          <div class="stat-card"><div class="stat-label">总库存(total_quantity)</div><div class="stat-value">{{ stats.totalQty }}</div></div>
          <div class="stat-card"><div class="stat-label">出库次数(out_count)</div><div class="stat-value">{{ records.filter(r => r.recordType === '出库').length }}</div></div>
          <div class="stat-card"><div class="stat-label">总价值(total_value)</div><div class="stat-value">{{ stats.totalAmount.toFixed(2) }}</div></div>
        </div>
        <div v-if="loading" class="am-card"><el-skeleton :rows="5" animated /></div>
        <div v-else-if="!items.length" class="am-empty">暂无库存物资</div>
        <el-table v-else :data="items" stripe border>
          <el-table-column prop="itemNo" label="编号" /><el-table-column prop="name" label="名称" />
          <el-table-column label="分类"><template #default="{ row }">{{ categoryName(row.categoryId) }}</template></el-table-column>
          <el-table-column prop="unit" label="单位" width="80" />
          <el-table-column prop="unitPrice" label="单价" width="100" />
          <el-table-column label="库存" width="100"><template #default="{ row }"><el-tag :type="row.quantity > 10 ? 'success' : row.quantity > 0 ? 'warning' : 'danger'">{{ row.quantity }}</el-tag></template></el-table-column>
          <el-table-column label="操作" width="150" fixed="right"><template #default="{ row }"><el-button link type="primary" @click="openEdit(row)">✏️</el-button><el-button v-perm="['stock_in','stock_out']" link type="danger" @click="remove(row)">🗑️</el-button></template></el-table-column>
        </el-table>
      </template>

      <template v-else>
        <div class="am-toolbar">
          <div class="spacer"></div>
          <el-button @click="startCheck">物资盘点</el-button>
          <el-button @click="printVisible = true">打印领用单</el-button>
        </div>
        <div v-if="!records.length" class="am-empty">暂无出入库记录</div>
        <el-table v-else :data="records" stripe border>
          <el-table-column prop="handleDate" label="日期" />
          <el-table-column prop="recordType" label="类型" />
          <el-table-column label="物资"><template #default="{ row }">{{ itemName(row.itemId) }}</template></el-table-column>
          <el-table-column prop="quantity" label="数量" />
          <el-table-column prop="price" label="单价" />
          <el-table-column prop="handler" label="领用人" />
          <el-table-column label="操作人"><template #default="{ row }">{{ row.handler || '-' }}</template></el-table-column>
          <el-table-column label="操作" width="100"><template #default="{ row }"><el-button link type="primary" @click="openPrint(row)">打印领用单</el-button></template></el-table-column>
        </el-table>
      </template>
    </div>

    <el-dialog v-model="formVisible" :title="editing ? '编辑物资' : '新增物资'" width="560px">
      <el-form :model="form" label-width="100px">
        <el-form-item label="编号"><el-input v-model="form.itemNo" /></el-form-item>
        <el-form-item label="名称"><el-input v-model="form.name" /></el-form-item>
        <el-form-item label="分类"><el-select v-model="form.categoryId" clearable style="width: 100%"><el-option v-for="c in categories" :key="c.id" :label="c.name" :value="c.id" /></el-select></el-form-item>
        <el-form-item label="单位"><el-input v-model="form.unit" /></el-form-item>
        <el-form-item label="单价"><el-input-number v-model="form.unitPrice" :min="0" :precision="2" /></el-form-item>
        <el-form-item label="数量"><el-input-number v-model="form.quantity" :min="0" /></el-form-item>
        <el-form-item label="最低库存"><el-input-number v-model="form.minStock" :min="0" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="form.remark" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="formVisible = false">取消</el-button><el-button type="primary" @click="save">保存</el-button></template>
    </el-dialog>

    <el-dialog v-model="moveVisible" title="出入库登记" width="480px">
      <el-form :model="moveForm" label-width="100px">
        <el-form-item label="类型"><el-select v-model="moveForm.recordType" style="width: 100%"><el-option label="入库" value="入库" /><el-option label="出库" value="出库" /><el-option label="领用出库" value="领用出库" /></el-select></el-form-item>
        <el-form-item label="数量"><el-input-number v-model="moveForm.quantity" :min="1" /></el-form-item>
        <el-form-item label="单价"><el-input-number v-model="moveForm.price" :min="0" :precision="2" /></el-form-item>
        <el-form-item label="日期"><el-date-picker v-model="moveForm.handleDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
        <el-form-item label="申请人"><el-input v-model="moveForm.applicant" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="moveForm.remark" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="moveVisible = false">取消</el-button><el-button type="primary" @click="move">提交</el-button></template>
    </el-dialog>

    <el-dialog v-model="printVisible" title="物资领用单" width="640px">
      <div id="print-area" class="print-sheet">
        <h2>物资领用单</h2>
        <table>
          <tr><th>物资名称</th><td>{{ printRecord.itemName }}</td><th>类型</th><td>{{ printRecord.recordType }}</td></tr>
          <tr><th>数量</th><td>{{ printRecord.quantity }}</td><th>单价</th><td>{{ printRecord.price }}</td></tr>
          <tr><th>金额</th><td>{{ printRecord.total }}</td><th>日期</th><td>{{ printRecord.handleDate }}</td></tr>
          <tr><th>申请人</th><td>{{ printRecord.applicant }}</td><th>经办人</th><td>{{ printRecord.handler }}</td></tr>
          <tr><th>备注</th><td colspan="3">{{ printRecord.remark }}</td></tr>
        </table>
        <div class="print-sign">领用人签字：____________　部门负责人：____________　发放人：____________</div>
      </div>
      <template #footer><el-button @click="printVisible = false">关闭</el-button><el-button type="primary" @click="printSheet">打印</el-button></template>
    </el-dialog>

    <el-dialog v-model="categoryVisible" title="物资分类管理" width="560px">
      <div class="am-toolbar"><div class="spacer"></div><el-button v-perm="'basic_edit'" type="primary" @click="openCategoryCreate">新增分类</el-button></div>
      <el-table :data="categories" stripe border size="small">
        <el-table-column prop="name" label="分类名称" min-width="140" />
        <el-table-column prop="code" label="编码" min-width="100" />
        <el-table-column prop="managerIds" label="管理人ID" min-width="120" />
        <el-table-column label="操作" width="130" v-perm="'basic_edit'"><template #default="{ row }"><el-button link type="primary" @click="openCategoryEdit(row)">编辑</el-button><el-button link type="danger" @click="removeCategory(row)">删除</el-button></template></el-table-column>
      </el-table>
      <template #footer><el-button @click="categoryVisible = false">关闭</el-button></template>
    </el-dialog>

    <el-dialog v-model="categoryFormVisible" title="分类编辑" width="440px" append-to-body>
      <el-form :model="categoryForm" label-width="90px">
        <el-form-item label="分类名称"><el-input v-model="categoryForm.name" /></el-form-item>
        <el-form-item label="编码"><el-input v-model="categoryForm.code" /></el-form-item>
        <el-form-item label="上级ID"><el-input-number v-model="categoryForm.parentId" :min="0" /></el-form-item>
        <el-form-item label="管理人ID"><el-input v-model="categoryForm.managerIds" placeholder="逗号分隔" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="categoryFormVisible = false">取消</el-button><el-button type="primary" @click="saveCategory">保存</el-button></template>
    </el-dialog>

    <el-dialog v-model="checkVisible" title="物资盘点" width="900px">
      <div v-if="checkStep === 1">
        <div class="am-toolbar">
          <el-select v-model="checkCategory" placeholder="全部分类" clearable style="width: 200px"><el-option v-for="c in categories" :key="c.id" :label="c.name" :value="c.id" /></el-select>
          <el-button @click="startCheck">载入物资</el-button>
          <div class="spacer"></div><el-button @click="exportCheck">导出 Excel</el-button>
        </div>
        <el-table :data="checkRows" stripe border size="small">
          <el-table-column type="index" label="序号" width="55" />
          <el-table-column prop="itemNo" label="编号" />
          <el-table-column prop="name" label="名称" />
          <el-table-column prop="categoryName" label="分类" />
          <el-table-column prop="unit" label="单位" width="70" />
          <el-table-column prop="quantity" label="账面数量" width="100" />
          <el-table-column label="实盘数量" width="130"><template #default="{ row }"><el-input-number v-model="row.actual" :min="0" size="small" /></template></el-table-column>
          <el-table-column label="差异" width="80"><template #default="{ row }">{{ checkDiff(row) }}</template></el-table-column>
        </el-table>
      </div>
      <div v-else>
        <div class="stat-row">
          <div class="stat-card"><div class="stat-label">盘点物资</div><div class="stat-value">{{ checkStats.total }}</div></div>
          <div class="stat-card"><div class="stat-label">差异项</div><div class="stat-value am-error">{{ checkStats.low }}</div></div>
          <div class="stat-card"><div class="stat-label">差异数量合计</div><div class="stat-value">{{ checkStats.amount }}</div></div>
        </div>
        <el-table :data="checkRows" stripe border size="small">
          <el-table-column type="index" label="序号" width="55" />
          <el-table-column prop="name" label="名称" />
          <el-table-column prop="quantity" label="账面" />
          <el-table-column prop="actual" label="实盘" />
          <el-table-column label="差异"><template #default="{ row }">{{ checkDiff(row) }}</template></el-table-column>
          <el-table-column label="状态"><template #default="{ row }"><el-tag :type="checkTagType(checkDiff(row))">{{ checkTagText(checkDiff(row)) }}</el-tag></template></el-table-column>
        </el-table>
      </div>
      <template #footer>
        <template v-if="checkStep === 1">
          <el-button @click="checkVisible = false">取消</el-button>
          <el-button type="primary" @click="submitCheck">提交盘点</el-button>
        </template>
        <template v-else>
          <el-button @click="exportCheck">导出结果</el-button>
          <el-button @click="checkVisible = false">关闭</el-button>
        </template>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.stat-row { display: flex; gap: 12px; margin-bottom: 14px; }
.stat-card { flex: 1; background: var(--am-bg); border: 1px solid var(--am-line); border-radius: 6px; padding: 12px 16px; }
.stat-label { font-size: 12px; color: var(--am-muted); }
.stat-value { font-size: 22px; font-weight: 700; margin-top: 4px; }
</style>
