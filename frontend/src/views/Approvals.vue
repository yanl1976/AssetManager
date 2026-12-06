<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { operationApi } from '../api'
import { useUserStore } from '../store/user'

const userStore = useUserStore()
const pending = ref([])
const approved = ref([])
const loading = ref(false)
const activeTab = ref('pending')
const reviewVisible = ref(false)
const reviewForm = ref({})

async function load() {
  loading.value = true
  try {
    const [p, a] = await Promise.all([operationApi.approvals(), operationApi.approvedApprovals()])
    pending.value = p || []
    approved.value = a || []
  } catch (e) {
    ElMessage.error(e.message || '加载失败')
    pending.value = []
    approved.value = []
  } finally {
    loading.value = false
  }
}

function openReview(row, ok) {
  reviewForm.value = {
    type: row.type,
    id: row.id,
    approved: ok,
    reviewer: userStore.profile?.name || '',
    reviewRemark: '',
    disposalMethod: '',
    disposalDate: '',
    disposalRemark: '',
  }
  reviewVisible.value = true
}

async function submitReview() {
  try {
    const notice = await operationApi.reviewApproval(reviewForm.value)
    if (notice) ElMessage.warning(notice)
    else ElMessage.success('审批已提交')
    reviewVisible.value = false
    await load()
  } catch (e) {
    ElMessage.error(e.message || '审批失败')
  }
}

async function removeApproval(row) {
  try {
    await ElMessageBox.confirm('确认作废该审批记录？原流水将保留并标记作废，资产状态不回滚。', '提示', { type: 'warning' })
    await operationApi.deleteApproval(row.id)
    ElMessage.success('已作废')
    await load()
  } catch (e) {
    if (e && e !== 'cancel') ElMessage.error(e.message || '删除失败')
  }
}

function typeLabel(type) {
  return { transaction: '领用归还', scrap: '报废', exchange: '以旧换新' }[type] || type || '-'
}
function resultTag(type) {
  if (type === '已通过') return 'success'
  if (type === '已拒绝') return 'danger'
  return 'info'
}

onMounted(load)
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <div class="am-toolbar">
        <div class="am-title">📋 审批管理</div>
        <div class="spacer"></div>
        <el-button @click="load">刷新</el-button>
      </div>

      <el-tabs v-model="activeTab">
        <el-tab-pane name="pending">
          <template #label>⏳ 待审批 <el-badge :value="pending.length" class="tab-badge" /></template>
          <div v-if="loading" class="am-card"><el-skeleton :rows="5" animated /></div>
          <div v-else-if="!pending.length" class="am-empty">暂无待审批的申请</div>
          <div v-else class="am-table-wrap">
            <el-table :data="pending" stripe border>
              <el-table-column type="index" label="序号" width="60" />
              <el-table-column label="类型" width="110"><template #default="{ row }"><el-tag type="warning">{{ typeLabel(row.type) }}</el-tag></template></el-table-column>
              <el-table-column prop="assetNo" label="资产编号" min-width="150" />
              <el-table-column prop="assetName" label="资产名称" min-width="160" />
              <el-table-column prop="applicant" label="申请人" width="120" />
              <el-table-column prop="applyDate" label="日期" width="120" />
              <el-table-column label="操作" width="180" fixed="right">
                <template #default="{ row }">
                  <el-button v-perm="['asset_borrow','asset_return','asset_scrap','tool_exchange']" link type="success" @click="openReview(row, true)">通过</el-button>
                  <el-button v-perm="['asset_borrow','asset_return','asset_scrap','tool_exchange']" link type="danger" @click="openReview(row, false)">驳回</el-button>
                  <el-button v-if="userStore.profile?.role === 'admin'" link type="warning" @click="removeApproval(row)">作废</el-button>
                </template>
              </el-table-column>
            </el-table>
          </div>
        </el-tab-pane>

        <el-tab-pane name="approved">
          <template #label>✅ 已审批</template>
          <div v-if="loading" class="am-card"><el-skeleton :rows="5" animated /></div>
          <div v-else-if="!approved.length" class="am-empty">暂无审批记录</div>
          <div v-else class="am-table-wrap">
            <el-table :data="approved" stripe border>
              <el-table-column type="index" label="序号" width="60" />
              <el-table-column label="类型" width="110"><template #default="{ row }">{{ typeLabel(row.type) }}</template></el-table-column>
              <el-table-column prop="assetNo" label="资产编号" min-width="150" />
              <el-table-column prop="assetName" label="资产名称" min-width="160" />
              <el-table-column prop="applicant" label="申请人" width="120" />
              <el-table-column prop="approvalDate" label="审批日期" width="120" />
              <el-table-column label="审批结果" width="100">
                <template #default="{ row }"><el-tag :type="resultTag(row.result)">{{ row.result || '-' }}</el-tag></template>
              </el-table-column>
              <el-table-column prop="summary" label="审批意见" min-width="220" show-overflow-tooltip />
              <el-table-column v-if="userStore.profile?.role === 'admin'" label="操作" width="80" fixed="right">
                <template #default="{ row }"><el-button link type="warning" @click="removeApproval(row)">作废</el-button></template>
              </el-table-column>
            </el-table>
          </div>
        </el-tab-pane>
      </el-tabs>
    </div>

    <el-dialog v-model="reviewVisible" title="审批" width="560px">
      <el-form :model="reviewForm" label-width="100px">
        <el-form-item label="审核人"><el-input v-model="reviewForm.reviewer" /></el-form-item>
        <el-form-item label="审核日期"><el-date-picker v-model="reviewForm.reviewDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
        <el-form-item label="审核意见"><el-input v-model="reviewForm.reviewRemark" type="textarea" :rows="2" /></el-form-item>
        <template v-if="reviewForm.type === 'scrap' && reviewForm.approved">
          <el-form-item label="处置方式"><el-input v-model="reviewForm.disposalMethod" /></el-form-item>
          <el-form-item label="处置日期"><el-date-picker v-model="reviewForm.disposalDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
          <el-form-item label="处置说明"><el-input v-model="reviewForm.disposalRemark" type="textarea" :rows="2" /></el-form-item>
        </template>
      </el-form>
      <template #footer>
        <el-button @click="reviewVisible = false">取消</el-button>
        <el-button type="primary" @click="submitReview">提交审批</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.tab-badge { margin-left: 6px; vertical-align: middle; }
</style>
