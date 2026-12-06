<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { assetApi, operationApi } from '../api'

const activeTab = ref('applications')
const applications = ref([])
const warehouse = ref([])
const warehouseStatus = ref('')
const assets = ref([])
const loading = ref(false)
const warehouseLoading = ref(false)
const applyVisible = ref(false)
const reviewVisible = ref(false)
const disposeVisible = ref(false)
const applyForm = ref({})
const reviewForm = ref({})
const disposeForm = ref({})

async function loadApplications() {
  loading.value = true
  try {
    applications.value = await operationApi.scrap({})
  } catch { applications.value = [] } finally { loading.value = false }
}

async function loadWarehouse() {
  warehouseLoading.value = true
  try {
    warehouse.value = await operationApi.scrapWarehouse({ status: warehouseStatus.value || undefined })
  } catch { warehouse.value = [] } finally { warehouseLoading.value = false }
}

async function loadAssets() {
  try {
    const data = await assetApi.page({ current: 1, size: 200 })
    assets.value = data.records || []
  } catch { /* 已在请求层提示 */ }
}

async function reload() {
  await Promise.all([loadApplications(), loadWarehouse(), loadAssets()])
}

function openApply() { applyForm.value = {}; applyVisible.value = true }

function openReview(row, approved) {
  reviewForm.value = { id: row.id, approved, reviewer: '', reviewRemark: '', disposalMethod: '', disposalDate: '', disposalRemark: '' }
  reviewVisible.value = true
}

function openDispose(row) {
  disposeForm.value = {
    applicationId: row.id,
    disposalMethod: '',
    disposalDate: '',
    disposalRemark: '',
  }
  disposeVisible.value = true
}

async function submitApply() {
  if (!applyForm.value.assetId) { ElMessage.warning('请选择资产'); return }
  try {
    await operationApi.applyScrap(applyForm.value)
    ElMessage.success('申请已提交')
    applyVisible.value = false
    await reload()
  } catch (error) { ElMessage.error(error.message || '提交失败') }
}

async function submitReview() {
  try {
    await operationApi.reviewScrap(reviewForm.value)
    ElMessage.success('审批已提交')
    reviewVisible.value = false
    await reload()
  } catch (error) { ElMessage.error(error.message || '审批失败') }
}

async function submitDispose() {
  try {
    await operationApi.disposeScrap(disposeForm.value)
    ElMessage.success('处置已登记')
    disposeVisible.value = false
    await reload()
  } catch (error) { ElMessage.error(error.message || '登记失败') }
}

function assetLabel(id) {
  const a = assets.value.find(item => String(item.id) === String(id))
  return a ? `${a.assetNo} ${a.name}` : String(id)
}

function statusType(status) {
  return status === 'approved' || status === '已报废' ? 'danger'
    : status === 'disposed' || status === '已处置' ? 'info'
      : status === 'rejected' ? 'info' : 'warning'
}

onMounted(reload)
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <div class="am-toolbar">
        <el-button v-perm="['asset_scrap','scrap_list']" type="primary" @click="openApply">报废申请</el-button>
        <div class="spacer"></div>
        <el-button @click="reload">刷新</el-button>
      </div>

      <el-tabs v-model="activeTab">
        <el-tab-pane label="报废申请" name="applications">
          <div v-if="loading" class="am-card"><el-skeleton :rows="5" animated /></div>
          <div v-else-if="!applications.length" class="am-empty">暂无报废申请</div>
          <div v-else class="am-table-wrap">
            <el-table :data="applications" stripe border>
              <el-table-column label="资产" min-width="170"><template #default="{ row }">{{ assetLabel(row.assetId) }}</template></el-table-column>
              <el-table-column prop="applicant" label="申请人" />
              <el-table-column prop="applyDate" label="申请日期" />
              <el-table-column prop="scrapReason" label="原因" min-width="180" />
              <el-table-column label="状态" width="110"><template #default="{ row }"><el-tag :type="statusType(row.status)">{{ row.status }}</el-tag></template></el-table-column>
              <el-table-column prop="reviewer" label="审核人" />
              <el-table-column prop="disposalMethod" label="处置方式" />
              <el-table-column label="操作" width="200" fixed="right">
                <template #default="{ row }">
                  <template v-if="row.status === 'pending'">
                    <el-button v-perm="'scrap_list'" link type="primary" @click="openReview(row, true)">通过</el-button>
                    <el-button v-perm="'scrap_list'" link type="danger" @click="openReview(row, false)">驳回</el-button>
                  </template>
                  <el-button v-else-if="row.status === 'approved'" v-perm="'scrap_list'" link type="warning" @click="openDispose(row)">登记处置</el-button>
                  <span v-else class="am-muted">已处理</span>
                </template>
              </el-table-column>
            </el-table>
          </div>
        </el-tab-pane>

        <el-tab-pane label="报废仓库" name="warehouse">
          <div class="am-toolbar">
            <el-select v-model="warehouseStatus" placeholder="全部状态" clearable style="width: 180px" @change="loadWarehouse">
              <el-option label="已报废" value="已报废" />
              <el-option label="已废弃" value="已废弃" />
              <el-option label="已处置" value="已处置" />
            </el-select>
            <div class="spacer"></div>
            <el-button @click="loadWarehouse">刷新仓库</el-button>
          </div>
          <div v-if="warehouseLoading" class="am-card"><el-skeleton :rows="5" animated /></div>
          <div v-else-if="!warehouse.length" class="am-empty">仓库暂无记录</div>
          <div v-else class="am-table-wrap">
            <el-table :data="warehouse" stripe border>
              <el-table-column prop="assetNo" label="资产编号" min-width="150" />
              <el-table-column prop="name" label="名称" min-width="170" />
              <el-table-column prop="model" label="型号" />
              <el-table-column prop="status" label="状态" width="110"><template #default="{ row }"><el-tag :type="statusType(row.status)">{{ row.status }}</el-tag></template></el-table-column>
              <el-table-column prop="location" label="存放位置" />
              <el-table-column prop="updateTime" label="更新时间" />
            </el-table>
          </div>
        </el-tab-pane>
      </el-tabs>
    </div>

    <el-dialog v-model="applyVisible" title="报废申请" width="560px">
      <el-form :model="applyForm" label-width="100px">
        <el-form-item label="资产"><el-select v-model="applyForm.assetId" filterable style="width: 100%"><el-option v-for="a in assets" :key="a.id" :label="`${a.assetNo} ${a.name}`" :value="a.id" /></el-select></el-form-item>
        <el-form-item label="申请人"><el-input v-model="applyForm.applicant" /></el-form-item>
        <el-form-item label="日期"><el-date-picker v-model="applyForm.applyDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
        <el-form-item label="资产状况"><el-input v-model="applyForm.assetCondition" /></el-form-item>
        <el-form-item label="报废原因"><el-input v-model="applyForm.scrapReason" type="textarea" :rows="3" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="applyVisible = false">取消</el-button><el-button type="primary" @click="submitApply">提交</el-button></template>
    </el-dialog>

    <el-dialog v-model="reviewVisible" title="报废审批" width="560px">
      <el-form :model="reviewForm" label-width="100px">
        <el-form-item label="审核人"><el-input v-model="reviewForm.reviewer" /></el-form-item>
        <el-form-item label="审核日期"><el-date-picker v-model="reviewForm.reviewDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
        <el-form-item label="审核意见"><el-input v-model="reviewForm.reviewRemark" type="textarea" :rows="2" /></el-form-item>
        <template v-if="reviewForm.approved">
          <el-form-item label="处置方式"><el-input v-model="reviewForm.disposalMethod" /></el-form-item>
          <el-form-item label="处置日期"><el-date-picker v-model="reviewForm.disposalDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
          <el-form-item label="处置说明"><el-input v-model="reviewForm.disposalRemark" /></el-form-item>
        </template>
      </el-form>
      <template #footer><el-button @click="reviewVisible = false">取消</el-button><el-button type="primary" @click="submitReview">提交审批</el-button></template>
    </el-dialog>

    <el-dialog v-model="disposeVisible" title="处置登记" width="560px">
      <el-form :model="disposeForm" label-width="100px">
        <el-form-item label="处置方式"><el-input v-model="disposeForm.disposalMethod" /></el-form-item>
        <el-form-item label="处置日期"><el-date-picker v-model="disposeForm.disposalDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
        <el-form-item label="处置说明"><el-input v-model="disposeForm.disposalRemark" type="textarea" :rows="2" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="disposeVisible = false">取消</el-button><el-button type="primary" @click="submitDispose">提交</el-button></template>
    </el-dialog>
  </div>
</template>
