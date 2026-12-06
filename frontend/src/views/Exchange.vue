<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { assetApi, operationApi, stockApi } from '../api'

const records = ref([])
const assets = ref([])
const items = ref([])
const loading = ref(false)
const applyVisible = ref(false)
const reviewVisible = ref(false)
const applyForm = ref({})
const reviewForm = ref({})

async function load() {
  loading.value = true
  try { records.value = await operationApi.exchange({}) }
  catch { records.value = [] } finally { loading.value = false }
}

async function loadOptions() {
  try {
    const [a, i] = await Promise.all([assetApi.page({ current: 1, size: 200 }), stockApi.items({})])
    assets.value = a.records || []
    items.value = i || []
  } catch { /* 已在请求层提示 */ }
}

function openApply() { applyForm.value = {}; applyVisible.value = true }
function openReview(row, approved) {
  reviewForm.value = { id: row.id, approved, reviewer: '', reviewRemark: '' }
  reviewVisible.value = true
}

async function submitApply() {
  if (!applyForm.value.oldAssetId) { ElMessage.warning('请选择旧资产'); return }
  try {
    await operationApi.applyExchange(applyForm.value)
    ElMessage.success('申请已提交')
    applyVisible.value = false
    load()
  } catch (error) { ElMessage.error(error.message || '提交失败') }
}

async function submitReview() {
  try {
    await operationApi.reviewExchange(reviewForm.value)
    ElMessage.success('审批已提交')
    reviewVisible.value = false
    await Promise.all([load(), loadOptions()])
  } catch (error) { ElMessage.error(error.message || '审批失败') }
}

function assetLabel(id) {
  const a = assets.value.find(item => item.id === id)
  return a ? `${a.assetNo} ${a.name}` : id ? String(id) : '-'
}

onMounted(() => { load(); loadOptions() })
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <div class="am-toolbar"><el-button type="primary" @click="openApply">以旧换新申请</el-button><div class="spacer"></div><el-button @click="load">刷新</el-button></div>
      <div v-if="loading" class="am-card"><el-skeleton :rows="5" animated /></div>
      <div v-else-if="!records.length" class="am-empty">暂无以旧换新记录</div>
      <div v-else class="am-table-wrap">
        <el-table :data="records" stripe border>
          <el-table-column label="旧资产" min-width="170"><template #default="{ row }">{{ assetLabel(row.oldAssetId) }}</template></el-table-column>
          <el-table-column label="新资产" min-width="170"><template #default="{ row }">{{ assetLabel(row.newAssetId) }}</template></el-table-column>
          <el-table-column prop="newItemName" label="新物资" />
          <el-table-column prop="applicant" label="申请人" />
          <el-table-column prop="applyDate" label="申请日期" />
          <el-table-column label="状态" width="100"><template #default="{ row }"><el-tag :type="row.status === 'approved' ? 'success' : row.status === 'rejected' ? 'info' : 'warning'">{{ row.status }}</el-tag></template></el-table-column>
          <el-table-column label="操作" width="150" fixed="right"><template #default="{ row }"><template v-if="row.status === 'pending'"><el-button link type="primary" @click="openReview(row, true)">通过</el-button><el-button link type="danger" @click="openReview(row, false)">驳回</el-button></template><span v-else class="am-muted">已处理</span></template></el-table-column>
        </el-table>
      </div>
    </div>

    <el-dialog v-model="applyVisible" title="以旧换新申请" width="560px">
      <el-form :model="applyForm" label-width="100px">
        <el-form-item label="旧资产"><el-select v-model="applyForm.oldAssetId" filterable style="width: 100%"><el-option v-for="a in assets" :key="a.id" :label="`${a.assetNo} ${a.name}`" :value="a.id" /></el-select></el-form-item>
        <el-form-item label="新资产"><el-select v-model="applyForm.newAssetId" filterable clearable style="width: 100%"><el-option v-for="a in assets" :key="a.id" :label="`${a.assetNo} ${a.name}`" :value="a.id" /></el-select></el-form-item>
        <el-form-item label="新物资"><el-select v-model="applyForm.newItemId" filterable clearable style="width: 100%"><el-option v-for="i in items" :key="i.id" :label="i.name" :value="i.id" /></el-select></el-form-item>
        <el-form-item label="申请人"><el-input v-model="applyForm.applicant" /></el-form-item>
        <el-form-item label="日期"><el-date-picker v-model="applyForm.applyDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
        <el-form-item label="旧物磨损"><el-input v-model="applyForm.oldWearLevel" /></el-form-item>
        <el-form-item label="说明"><el-input v-model="applyForm.reason" type="textarea" :rows="3" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="applyVisible = false">取消</el-button><el-button type="primary" @click="submitApply">提交</el-button></template>
    </el-dialog>

    <el-dialog v-model="reviewVisible" title="以旧换新审批" width="480px">
      <el-form :model="reviewForm" label-width="100px">
        <el-form-item label="审核人"><el-input v-model="reviewForm.reviewer" /></el-form-item>
        <el-form-item label="审核日期"><el-date-picker v-model="reviewForm.reviewDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
        <el-form-item label="审核意见"><el-input v-model="reviewForm.reviewRemark" type="textarea" :rows="3" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="reviewVisible = false">取消</el-button><el-button type="primary" @click="submitReview">提交审批</el-button></template>
    </el-dialog>
  </div>
</template>
