<script setup>
import { onMounted, ref } from 'vue'
import { reportApi } from '../api'
import OrgFilter from '../components/OrgFilter.vue'

const orgId = ref(null)
const overview = ref(null)
const categories = ref([])
const organizations = ref([])
const loading = ref(false)
const error = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [o, c, g] = await Promise.all([
      reportApi.overview({ orgId: orgId.value || undefined }),
      reportApi.byCategory({ orgId: orgId.value || undefined }),
      reportApi.byOrganization(),
    ])
    overview.value = o
    categories.value = c || []
    organizations.value = g || []
  } catch (e) {
    error.value = e.message || '加载失败'
  } finally { loading.value = false }
}

function money(value) {
  return Number(value || 0).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
}

onMounted(load)
</script>

<template>
  <div class="am-page">
    <div v-if="loading" class="am-card"><el-skeleton :rows="8" animated /></div>
    <div v-else-if="error" class="am-card am-error">加载失败：{{ error }} <el-button link type="primary" @click="load">重试</el-button></div>
    <template v-else-if="overview">
      <div class="am-card">
        <div class="am-toolbar"><div class="am-card-title">资产统计口径</div><div class="spacer"></div><OrgFilter v-model="orgId" width="180px" @change="load" /></div>
        <el-descriptions :column="3" border>
          <el-descriptions-item label="资产总数">{{ overview.assetCount }}</el-descriptions-item>
          <el-descriptions-item label="原值合计">{{ money(overview.totalOriginalValue) }}</el-descriptions-item>
          <el-descriptions-item label="净值合计">{{ money(overview.totalNetValue) }}</el-descriptions-item>
          <el-descriptions-item label="已借出">{{ overview.borrowedCount }}</el-descriptions-item>
          <el-descriptions-item label="已报废">{{ overview.scrappedCount }}</el-descriptions-item>
          <el-descriptions-item label="库存预警">{{ overview.stockWarningCount }}</el-descriptions-item>
        </el-descriptions>
        <div class="am-muted" style="margin-top: 12px">口径：资产台账全量（含历史迁移数据）；金额单位=元；状态为台账当前状态。</div>
      </div>
      <div class="am-chart-grid">
        <div class="am-card"><div class="am-card-title">按资产分类</div>
          <div v-if="!categories.length" class="am-empty">暂无数据</div>
          <el-table v-else :data="categories" size="small" border><el-table-column prop="categoryName" label="分类" /><el-table-column prop="count" label="数量" width="100" /></el-table>
        </div>
        <div class="am-card"><div class="am-card-title">按所属组织</div>
          <div v-if="!organizations.length" class="am-empty">暂无数据</div>
          <el-table v-else :data="organizations" size="small" border><el-table-column prop="orgName" label="组织" /><el-table-column prop="count" label="数量" width="100" /></el-table>
        </div>
      </div>
    </template>
  </div>
</template>

<style scoped>
.am-chart-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 14px; }
@media (max-width: 860px) { .am-chart-grid { grid-template-columns: 1fr; } }
</style>
