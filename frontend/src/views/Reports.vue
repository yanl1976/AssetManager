<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { reportApi, genericApi } from '../api'
import { useUserStore } from '../store/user'

const router = useRouter()
const userStore = useUserStore()
const overview = ref({})
const typeRows = ref([])
const dep = ref({})
const categoryRows = ref([])
const statusRows = ref([])

const total = computed(() => overview.value.total || 0)
function pct(count) { return total.value ? (Number(count) / total.value * 100).toFixed(1) + '%' : '0%' }

async function load() {
  try {
    const [o, t, d, c] = await Promise.all([
      reportApi.overview(), reportApi.byType(), reportApi.depreciation(), reportApi.byCategory(),
    ])
    overview.value = o || {}
    typeRows.value = t || []
    dep.value = d || {}
    categoryRows.value = c || []
    statusRows.value = Object.entries(overview.value.byStatus || {}).map(([name, count]) => ({ name, count }))
  } catch { /* 请求层已提示 */ }
}

onMounted(load)
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <div class="am-toolbar"><div class="am-card-title">📈 资产报表统计</div><div class="spacer"></div><el-button @click="load">刷新</el-button></div>
      <div class="stat-row">
        <div class="stat-card"><div class="stat-label">资产总数</div><div class="stat-value">{{ total }}</div></div>
        <div class="stat-card"><div class="stat-label">原值合计</div><div class="stat-value">{{ Number(overview.totalOriginal || 0).toFixed(2) }}</div></div>
        <div class="stat-card"><div class="stat-label">净值合计</div><div class="stat-value">{{ Number(overview.totalNet || 0).toFixed(2) }}</div></div>
      </div>

      <div class="am-card-title">📊 资产汇总</div>
      <el-descriptions :column="3" border>
        <el-descriptions-item label="资产总数">{{ overview.total || 0 }}</el-descriptions-item>
        <el-descriptions-item label="采购金额合计">{{ Number(overview.totalPurchase || 0).toFixed(2) }}</el-descriptions-item>
        <el-descriptions-item label="原值合计">{{ Number(overview.totalOriginal || 0).toFixed(2) }}</el-descriptions-item>
        <el-descriptions-item label="净值合计">{{ Number(overview.totalNet || 0).toFixed(2) }}</el-descriptions-item>
      </el-descriptions>

      <div class="am-card-title" style="margin-top: 18px">📉 折旧与减值统计</div>
      <el-descriptions :column="3" border>
        <el-descriptions-item label="累计折旧">{{ Number(dep.totalDepreciation || 0).toFixed(2) }}</el-descriptions-item>
        <el-descriptions-item label="已报废资产原值">{{ Number(dep.scrappedOriginal || 0).toFixed(2) }}</el-descriptions-item>
        <el-descriptions-item label="已报废资产减值">{{ Number(dep.scrappedImpairment || 0).toFixed(2) }}</el-descriptions-item>
      </el-descriptions>

      <div class="am-card-title" style="margin-top: 18px">🏷️ 资产类型分布</div>
      <el-table :data="typeRows" stripe border size="small">
        <el-table-column prop="typeName" label="资产类型" />
        <el-table-column prop="count" label="数量" />
        <el-table-column label="占比"><template #default="{ row }">{{ pct(row.count) }}</template></el-table-column>
      </el-table>

      <div class="am-card-title" style="margin-top: 18px">📂 分类分布</div>
      <el-table :data="categoryRows" stripe border size="small">
        <el-table-column prop="categoryName" label="资产分类" />
        <el-table-column prop="count" label="数量" />
        <el-table-column label="占比"><template #default="{ row }">{{ pct(row.count) }}</template></el-table-column>
      </el-table>

      <div class="am-card-title" style="margin-top: 18px">📊 状态分布</div>
      <el-table :data="statusRows" stripe border size="small">
        <el-table-column prop="name" label="状态" />
        <el-table-column prop="count" label="数量" />
        <el-table-column label="占比"><template #default="{ row }">{{ pct(row.count) }}</template></el-table-column>
      </el-table>
    </div>
  </div>
</template>

<style scoped>
.stat-row { display: flex; gap: 12px; margin-bottom: 14px; }
.stat-card { flex: 1; background: var(--am-bg); border: 1px solid var(--am-line); border-radius: 6px; padding: 12px 16px; }
.stat-label { font-size: 12px; color: var(--am-muted); }
.stat-value { font-size: 22px; font-weight: 700; margin-top: 4px; }
</style>
