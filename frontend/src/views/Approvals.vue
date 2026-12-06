<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { assetApi, operationApi } from '../api'

const items = ref([])
const assets = ref([])
const loading = ref(false)
const error = ref('')
const reviewVisible = ref(false)
const reviewForm = ref({})

async function load() {
  loading.value = true
  error.value = ''
  try {
    items.value = await operationApi.approvals()
  } catch (e) {
    error.value = e.message || '加载失败'
    items.value = []
  } finally {
    loading.value = false
  }
}

async function loadAssets() {
  try {
    const data = await assetApi.page({ current: 1, size: 200 })
    assets.value = data.records || []
  } catch { /* 请求层已提示 */ }
}

function openReview(row, approved) {
  reviewForm.value = {
    type: row.type,
    id: row.id,
    approved,
    reviewer: '',
    reviewRemark: '',
    disposalMethod: '',
    disposalDate: '',
    disposalRemark: '',
  }
  reviewVisible.value = true
}

async function submitReview() {
  try {
    await operationApi.reviewApproval(reviewForm.value)
    ElMessage.success('审批已提交')
    reviewVisible.value = false
    await load()
  } catch (e) {
    ElMessage.error(e.message || '审批失败')
  }
}

const assetLabel = computed(() => (id) => {
  const asset = assets.value.find(a => String(a.id) === String(id))
  return asset ? `${asset.assetNo} ${asset.name}` : id ? String(id) : '-'
})

function typeLabel(type) {
  return { transaction: '领用归还', scrap: '报废', exchange: '以旧换新' }[type] || type
}

onMounted(() => { load(); loadAssets() })
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <div class="am-toolbar">
        <div class="am-title">待我审批</div>
        <div class="spacer"></div>
        <el-button @click="load">刷新</el-button>
      </div>

      <div v-if="loading" class="am-card"><el-skeleton :rows="5" animated /></div>
      <div v-else-if="error" class="am-error">{{ error }}<el-button link type="primary" @click="load">重试</el-button></div>
      <div v-else-if="!items.length" class="am-empty">暂无待审批事项</div>
      <div v-else class="am-table-wrap">
        <el-table :data="items" stripe border>
          <el-table-column label="类型" width="110"><template #default="{ row }"><el-tag type="warning">{{ typeLabel(row.type) }}</el-tag></template></el-table-column>
          <el-table-column prop="title" label="事项" width="130" />
          <el-table-column label="资产" min-width="180"><template #default="{ row }">{{ assetLabel(row.assetId) }}</template></el-table-column>
          <el-table-column prop="applicant" label="申请人" width="120" />
          <el-table-column prop="applyDate" label="申请日期" width="120" />
          <el-table-column prop="summary" label="说明" min-width="220" show-overflow-tooltip />
          <el-table-column label="操作" width="150" fixed="right">
            <template #default="{ row }">
              <el-button v-perm="['asset_borrow','asset_return','asset_scrap','tool_exchange']" link type="primary" @click="openReview(row, true)">通过</el-button>
              <el-button v-perm="['asset_borrow','asset_return','asset_scrap','tool_exchange']" link type="danger" @click="openReview(row, false)">驳回</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <el-dialog v-model="reviewVisible" title="审批" width="560px">
      <el-form :model="reviewForm" label-width="100px">
        <el-form-item label="审核人"><el-input v-model="reviewForm.reviewer" /></el-form-item>
        <el-form-item label="审核日期"><el-date-picker v-model="reviewForm.reviewDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
        <el-form-item label="审核意见"><el-input v-model="reviewForm.reviewRemark" type="textarea" :rows="2" /></el-form-item>
        <template v-if="reviewForm.type === 'scrap' && reviewForm.approved">
          <el-form-item label="处置方式"><el-input v-model="reviewForm.disposalMethod" /></el-form-item>
          <el-form-item label="处置日期"><el-date-picker v-model="reviewForm.disposalDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
          <el-form-item label="处置说明"><el-input v-model="reviewForm.disposalRemark" /></el-form-item>
        </template>
      </el-form>
      <template #footer>
        <el-button @click="reviewVisible = false">取消</el-button>
        <el-button type="primary" @click="submitReview">提交审批</el-button>
      </template>
    </el-dialog>
  </div>
</template>
