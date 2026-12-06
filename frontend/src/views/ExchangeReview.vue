<script setup>
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { operationApi, assetApi } from '../api'
import { useUserStore } from '../store/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const row = ref(null)
const assets = ref([])
const form = ref({ id: route.params.id, approved: true, reviewer: '', reviewDate: '', reviewRemark: '' })

async function load() {
  try {
    const [data, page] = await Promise.all([
      operationApi.exchange({}),
      assetApi.page({ current: 1, size: 300 }).catch(() => ({ records: [] })),
    ])
    assets.value = page.records || []
    row.value = data.find(r => String(r.id) === String(route.params.id)) || null
    if (row.value) {
      form.value.reviewer = userStore.profile?.name || ''
      form.value.reviewDate = new Date().toISOString().slice(0, 10)
    }
  } catch { row.value = null }
}

function assetLabel(ids) {
  if (!ids) return '-'
  return String(ids).split(',').map(id => {
    const a = assets.value.find(x => String(x.id) === String(id))
    return a ? `${a.assetNo} ${a.name}` : `#${id}`
  }).join('、')
}
function statusText(s) {
  return { pending: '待审批', approved: '已通过', rejected: '已拒绝' }[s] || s || '-'
}

async function submit() {
  try {
    await operationApi.reviewExchange(form.value)
    ElMessage.success('审批已提交')
    router.push('/tool/exchange/list')
  } catch (error) { ElMessage.error(error.message || '审批失败') }
}

onMounted(load)
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <div class="am-toolbar"><div class="am-card-title">以旧换新审批</div><div class="spacer"></div><el-button @click="router.push('/tool/exchange/list')">返回列表</el-button></div>
      <div v-if="!row" class="am-empty">申请不存在</div>
      <template v-else>
        <el-descriptions :column="2" border>
          <el-descriptions-item label="申请人">{{ row.applicant }}</el-descriptions-item>
          <el-descriptions-item label="申请日期">{{ row.applyDate }}</el-descriptions-item>
          <el-descriptions-item label="旧工具">{{ assetLabel(row.oldAssetIds || row.oldAssetId) }}</el-descriptions-item>
          <el-descriptions-item label="磨损等级">{{ row.oldWearLevel || '-' }}</el-descriptions-item>
          <el-descriptions-item label="新工具">{{ assetLabel(row.newAssetId) }}</el-descriptions-item>
          <el-descriptions-item label="新物资">{{ row.newItemName || assetLabel(row.newItemIds) }}</el-descriptions-item>
          <el-descriptions-item label="更换原因" :span="2">{{ row.reason || '-' }}</el-descriptions-item>
          <el-descriptions-item label="当前状态">{{ statusText(row.status) }}</el-descriptions-item>
          <el-descriptions-item label="审批人">{{ row.reviewer || '-' }}</el-descriptions-item>
          <el-descriptions-item label="审批意见" :span="2">{{ row.reviewRemark || '-' }}</el-descriptions-item>
        </el-descriptions>
        <template v-if="row.status === 'pending'">
          <el-form :model="form" label-width="100px" style="margin-top: 16px">
            <el-form-item label="审核人"><el-input v-model="form.reviewer" /></el-form-item>
            <el-form-item label="审核日期"><el-date-picker v-model="form.reviewDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
            <el-form-item label="审核意见"><el-input v-model="form.reviewRemark" type="textarea" :rows="2" /></el-form-item>
            <el-form-item label="审批结果">
              <el-radio-group v-model="form.approved">
                <el-radio-button :value="true">批准</el-radio-button>
                <el-radio-button :value="false">拒绝</el-radio-button>
              </el-radio-group>
            </el-form-item>
          </el-form>
          <div class="am-toolbar"><div class="spacer"></div><el-button v-perm="'tool_exchange'" type="primary" @click="submit">提交审批</el-button></div>
        </template>
      </template>
    </div>
  </div>
</template>
