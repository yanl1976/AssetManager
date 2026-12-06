<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { assetApi, operationApi } from '../api'

const applications = ref([])
const assets = ref([])
const status = ref('')
const loading = ref(false)
const applyVisible = ref(false)
const reviewVisible = ref(false)
const disposeVisible = ref(false)
const applyForm = ref({})
const reviewForm = ref({})
const disposeForm = ref({})
const conditions = ['轻微磨损', '中度磨损', '严重磨损', '完全报废', '损坏', '过时']
const disposalMethods = [{ label: '回收', value: 'recycle' }, { label: '丢弃', value: 'discard' }, { label: '变卖', value: 'sell' }]

async function load() {
  loading.value = true
  try { applications.value = await operationApi.scrap({ status: status.value || undefined }) }
  catch { applications.value = [] } finally { loading.value = false }
}
async function loadAssets() {
  try { assets.value = (await assetApi.page({ current: 1, size: 200 })).records || [] }
  catch { /* 请求层已提示 */ }
}
function openApply() { applyForm.value = { assetCondition: '完全报废' }; applyVisible.value = true }
function openReview(row, approved) {
  reviewForm.value = { id: row.id, approved, reviewer: '', reviewRemark: '', disposalMethod: '', disposalDate: '', disposalRemark: '' }
  reviewVisible.value = true
}
function openDispose(row) {
  disposeForm.value = { applicationId: row.id, disposalMethod: 'recycle', disposalDate: '', disposalRemark: '' }
  disposeVisible.value = true
}

async function submitApply() {
  if (!applyForm.value.assetId) { ElMessage.warning('请选择资产'); return }
  try {
    await operationApi.applyScrap(applyForm.value)
    ElMessage.success('申请已提交')
    applyVisible.value = false
    await load()
  } catch (error) { ElMessage.error(error.message || '提交失败') }
}
async function submitReview() {
  try {
    await operationApi.reviewScrap(reviewForm.value)
    ElMessage.success('审批已提交')
    reviewVisible.value = false
    await load()
  } catch (error) { ElMessage.error(error.message || '审批失败') }
}
async function submitDispose() {
  try {
    await operationApi.disposeScrap(disposeForm.value)
    ElMessage.success('处置已登记')
    disposeVisible.value = false
    await load()
  } catch (error) { ElMessage.error(error.message || '登记失败') }
}
async function cancel(row) {
  await ElMessageBox.confirm(`确认撤销 ${row.assetNo || ''} 的报废申请？`, '提示', { type: 'warning' })
  try { await operationApi.cancelScrap(row.id); ElMessage.success('已撤销'); await load() }
  catch (error) { ElMessage.error(error.message || '撤销失败') }
}

function assetLabel(id) {
  const a = assets.value.find(x => String(x.id) === String(id))
  return a ? `${a.assetNo} ${a.name}` : String(id)
}
function statusText(s) {
  return { pending: '待审批', approved: '已通过', rejected: '已拒绝', disposed: '已处置' }[s] || s || '-'
}
function statusType(s) {
  return { approved: 'danger', disposed: 'info', rejected: 'info', pending: 'warning' }[s] || 'info'
}
function methodLabel(v) {
  return disposalMethods.find(m => m.value === v)?.label || v || '-'
}

onMounted(() => { load(); loadAssets() })
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <div class="am-toolbar">
        <div class="am-card-title">资产报废</div>
        <div class="spacer"></div>
        <el-button v-perm="['asset_scrap','scrap_list']" type="primary" @click="openApply">报废申请</el-button>
      </div>
      <div class="am-toolbar">
        <el-select v-model="status" placeholder="全部状态" clearable style="width: 180px" @change="load">
          <el-option label="待审批" value="pending" /><el-option label="已通过" value="approved" /><el-option label="已拒绝" value="rejected" /><el-option label="已处置" value="disposed" />
        </el-select>
        <el-button @click="load">刷新</el-button>
        <div class="spacer"></div>
        <span class="am-muted">废旧物资仓库请到「业务管理 → 废旧物资」查看</span>
      </div>
      <div v-if="loading" class="am-card"><el-skeleton :rows="5" animated /></div>
      <div v-else-if="!applications.length" class="am-empty">暂无报废申请</div>
      <div v-else class="am-table-wrap">
        <el-table :data="applications" stripe border>
          <el-table-column label="资产" min-width="170"><template #default="{ row }">{{ assetLabel(row.assetId) }}</template></el-table-column>
          <el-table-column prop="applicant" label="申请人" width="110" />
          <el-table-column prop="applyDate" label="申请日期" width="120" />
          <el-table-column prop="scrapReason" label="报废原因" min-width="160" show-overflow-tooltip />
          <el-table-column prop="assetCondition" label="设备状况" width="110" />
          <el-table-column label="状态" width="100"><template #default="{ row }"><el-tag :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag></template></el-table-column>
          <el-table-column prop="reviewer" label="审核人" width="100" />
          <el-table-column label="处置方式" width="100"><template #default="{ row }">{{ methodLabel(row.disposalMethod) }}</template></el-table-column>
          <el-table-column label="操作" width="220" fixed="right">
            <template #default="{ row }">
              <template v-if="row.status === 'pending'">
                <el-button v-perm="'scrap_list'" link type="primary" @click="openReview(row, true)">通过</el-button>
                <el-button v-perm="'scrap_list'" link type="danger" @click="openReview(row, false)">驳回</el-button>
                <el-button v-perm="['asset_scrap','scrap_list']" link type="warning" @click="cancel(row)">撤销</el-button>
              </template>
              <el-button v-else-if="row.status === 'approved'" v-perm="'scrap_list'" link type="warning" @click="openDispose(row)">处置</el-button>
              <span v-else class="am-muted">已处理</span>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <el-dialog v-model="applyVisible" title="资产报废申请" width="560px">
      <el-form :model="applyForm" label-width="100px">
        <el-form-item label="资产"><el-select v-model="applyForm.assetId" filterable style="width: 100%"><el-option v-for="a in assets" :key="a.id" :label="`${a.assetNo} ${a.name}`" :value="a.id" /></el-select></el-form-item>
        <el-form-item label="申请人"><el-input v-model="applyForm.applicant" /></el-form-item>
        <el-form-item label="日期"><el-date-picker v-model="applyForm.applyDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
        <el-form-item label="设备状况"><el-select v-model="applyForm.assetCondition" style="width: 100%"><el-option v-for="c in conditions" :key="c" :label="c" :value="c" /></el-select></el-form-item>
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
          <el-form-item label="处置方式"><el-select v-model="reviewForm.disposalMethod" style="width: 100%"><el-option v-for="m in disposalMethods" :key="m.value" :label="m.label" :value="m.value" /></el-select></el-form-item>
          <el-form-item label="处置日期"><el-date-picker v-model="reviewForm.disposalDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
          <el-form-item label="处置说明"><el-input v-model="reviewForm.disposalRemark" type="textarea" :rows="2" /></el-form-item>
        </template>
      </el-form>
      <template #footer><el-button @click="reviewVisible = false">取消</el-button><el-button type="primary" @click="submitReview">提交审批</el-button></template>
    </el-dialog>

    <el-dialog v-model="disposeVisible" title="处置登记" width="560px">
      <el-form :model="disposeForm" label-width="100px">
        <el-form-item label="处置方式"><el-select v-model="disposeForm.disposalMethod" style="width: 100%"><el-option v-for="m in disposalMethods" :key="m.value" :label="m.label" :value="m.value" /></el-select></el-form-item>
        <el-form-item label="处置日期"><el-date-picker v-model="disposeForm.disposalDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
        <el-form-item label="处置说明"><el-input v-model="disposeForm.disposalRemark" type="textarea" :rows="2" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="disposeVisible = false">取消</el-button><el-button type="primary" @click="submitDispose">提交</el-button></template>
    </el-dialog>
  </div>
</template>
