<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { operationApi, assetApi } from '../api'
import { useUserStore } from '../store/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const repair = ref(null)
const asset = ref(null)
const prevId = ref(null)
const nextId = ref(null)

const isManager = computed(() => {
  const r = userStore.profile?.role
  return r === 'admin' || r === 'device_manager'
})

onMounted(async () => {
  try {
    const rows = await operationApi.repairs({})
    repair.value = rows.find(r => String(r.id) === String(route.params.id)) || null
    const idx = rows.findIndex(r => String(r.id) === String(route.params.id))
    prevId.value = idx > 0 ? rows[idx - 1].id : null
    nextId.value = idx >= 0 && idx < rows.length - 1 ? rows[idx + 1].id : null
    if (repair.value?.assetId) {
      try { asset.value = await assetApi.get(repair.value.assetId) } catch { asset.value = null }
    }
  } catch { repair.value = null }
})

const resultText = { pending: '维修中', completed: '已完成', failed: '维修失败' }
const afterText = { storage: '直接入库', return: '归还给原领用人', '': '-' }
function attachmentsList(value) {
  if (!value) return []
  return String(value).split(',').map(s => s.trim()).filter(Boolean)
}
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <div class="am-toolbar">
        <el-button v-if="prevId" @click="router.push(`/repairs/view/${prevId}`)">⬆️ 上一条</el-button>
        <el-button v-if="nextId" @click="router.push(`/repairs/view/${nextId}`)">⬇️ 下一条</el-button>
        <div class="spacer"></div>
        <el-button v-if="repair && isManager && repair.repairResult === 'pending'" type="primary" @click="router.push(`/repairs/edit/${repair.id}`)">编辑</el-button>
        <el-button @click="router.push('/repairs')">返回列表</el-button>
        <el-button v-if="repair && isManager && repair.repairResult !== 'pending'" type="warning" @click="router.push(`/repairs/add?asset_id=${repair.assetId}`)">二次维修</el-button>
      </div>
      <div v-if="!repair" class="am-empty">维修记录不存在</div>
      <template v-else>
        <div class="am-card-title">送修信息</div>
        <el-descriptions :column="2" border>
          <el-descriptions-item label="资产">{{ asset ? `${asset.assetNo} ${asset.name}` : repair.assetId }}</el-descriptions-item>
          <el-descriptions-item label="维修类型">{{ repair.repairType || '-' }}</el-descriptions-item>
          <el-descriptions-item label="送修日期">{{ repair.repairDate || '-' }}</el-descriptions-item>
          <el-descriptions-item label="送修方式">{{ repair.repairMethod || '-' }}</el-descriptions-item>
          <el-descriptions-item label="维修单位">{{ repair.repairVendor || '-' }}</el-descriptions-item>
          <el-descriptions-item label="操作人">{{ repair.handler || '-' }}</el-descriptions-item>
          <el-descriptions-item label="故障描述" :span="2">{{ repair.repairDesc || '-' }}</el-descriptions-item>
        </el-descriptions>
        <div class="am-card-title" style="margin-top: 18px">维修结果</div>
        <el-descriptions :column="2" border>
          <el-descriptions-item label="维修费用">{{ repair.repairCost ?? '-' }}</el-descriptions-item>
          <el-descriptions-item label="完成日期">{{ repair.repairCompleteDate || '-' }}</el-descriptions-item>
          <el-descriptions-item label="维修结果">{{ resultText[repair.repairResult] || repair.repairResult || '-' }}</el-descriptions-item>
          <el-descriptions-item label="修后去向">{{ afterText[repair.afterRepair] || repair.afterRepair || '-' }}</el-descriptions-item>
          <el-descriptions-item label="结果说明" :span="2">{{ repair.repairResultDesc || '-' }}</el-descriptions-item>
          <el-descriptions-item label="维修资料" :span="2">
            <div v-if="attachmentsList(repair.attachments).length" class="att-list">
              <a v-for="(u, i) in attachmentsList(repair.attachments)" :key="i" :href="u" target="_blank">{{ u }}</a>
            </div>
            <span v-else>-</span>
          </el-descriptions-item>
        </el-descriptions>
      </template>
    </div>
  </div>
</template>

<style scoped>
.att-list { display: flex; flex-wrap: wrap; gap: 10px; }
</style>
