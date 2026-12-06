<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { genericApi, stockApi } from '../api'
import OrgFilter from '../components/OrgFilter.vue'

const tab = ref('items')
const keyword = ref('')
const orgId = ref(null)
const items = ref([])
const warnings = ref([])
const records = ref([])
const categories = ref([])
const loading = ref(false)
const formVisible = ref(false)
const moveVisible = ref(false)
const editing = ref(false)
const form = ref({})
const moveForm = ref({})
const printVisible = ref(false)
const printRecord = ref({})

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

onMounted(() => { load(); loadCategories() })
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <el-tabs v-model="tab">
        <el-tab-pane label="物资台账" name="items">
          <div class="am-toolbar">
            <el-input v-model="keyword" placeholder="编号 / 名称" clearable style="width: 220px" @keyup.enter="load" />
            <OrgFilter v-model="orgId" width="180px" @change="load" />
            <el-button @click="load">查询</el-button>
            <div class="spacer"></div>
            <el-button v-perm="['stock_in','stock_out']" type="primary" @click="openCreate">新增物资</el-button>
          </div>
          <div v-if="loading" class="am-card"><el-skeleton :rows="5" animated /></div>
          <div v-else-if="!items.length" class="am-empty">暂无库存物资</div>
          <div v-else class="am-table-wrap">
            <el-table :data="items" stripe border>
              <el-table-column prop="itemNo" label="编号" min-width="120" />
              <el-table-column prop="name" label="名称" min-width="140" />
              <el-table-column label="分类" min-width="120"><template #default="{ row }">{{ categoryName(row.categoryId) }}</template></el-table-column>
              <el-table-column prop="unit" label="单位" width="80" />
              <el-table-column prop="unitPrice" label="单价" width="110" />
              <el-table-column label="数量" width="100"><template #default="{ row }"><span :class="{ 'am-error': row.minStock && row.quantity <= row.minStock }">{{ row.quantity }}</span></template></el-table-column>
              <el-table-column prop="minStock" label="最低库存" width="100" />
              <el-table-column label="操作" width="190" fixed="right"><template #default="{ row }"><el-button v-perm="['stock_in','stock_out']" link type="primary" @click="openMove(row)">出入库</el-button><el-button v-perm="['stock_in','stock_out']" link type="primary" @click="openEdit(row)">编辑</el-button><el-button v-perm="['stock_in','stock_out']" link type="danger" @click="remove(row)">删除</el-button></template></el-table-column>
            </el-table>
          </div>
        </el-tab-pane>
        <el-tab-pane label="库存预警" name="warnings">
          <div v-if="!warnings.length" class="am-empty">当前无低于最低库存的物资</div>
          <el-table v-else :data="warnings" stripe border>
            <el-table-column prop="itemNo" label="编号" /><el-table-column prop="name" label="名称" />
            <el-table-column prop="quantity" label="现有数量" /><el-table-column prop="minStock" label="最低库存" />
          </el-table>
        </el-tab-pane>
        <el-tab-pane label="出入库记录" name="records">
          <div v-if="!records.length" class="am-empty">暂无出入库记录</div>
          <el-table v-else :data="records" stripe border>
            <el-table-column label="物资" min-width="130"><template #default="{ row }">{{ itemName(row.itemId) }}</template></el-table-column>
            <el-table-column prop="recordType" label="类型" />
            <el-table-column prop="quantity" label="数量" />
            <el-table-column prop="price" label="单价" />
            <el-table-column prop="total" label="金额" />
            <el-table-column prop="applicant" label="申请人" />
            <el-table-column prop="handler" label="经办人" />
            <el-table-column prop="handleDate" label="日期" />
            <el-table-column prop="remark" label="备注" />
            <el-table-column label="操作" width="100" fixed="right"><template #default="{ row }"><el-button v-perm="['stock_view','stock_in','stock_out']" link type="primary" @click="openPrint(row)">打印领用单</el-button></template></el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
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
        <div class="print-sign">申请人签字：____________　经办人签字：____________</div>
      </div>
      <template #footer><el-button @click="printVisible = false">关闭</el-button><el-button type="primary" @click="printSheet">打印</el-button></template>
    </el-dialog>
  </div>
</template>
