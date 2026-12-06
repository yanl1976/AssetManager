<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { reportApi } from '../api'
import OrgFilter from '../components/OrgFilter.vue'

const router = useRouter()
const orgId = ref(null)
const data = ref(null)
const loading = ref(true)
const error = ref('')

function formatMoney(value) {
  return Number(value || 0).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    data.value = await reportApi.overview({ orgId: orgId.value || undefined })
  } catch (e) {
    error.value = e.message || '加载失败'
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="am-page">
    <div v-if="loading" class="am-card"><el-skeleton :rows="6" animated /></div>
    <div v-else-if="error" class="am-card am-error">加载失败：{{ error }} <el-button link type="primary" @click="load">重试</el-button></div>
    <template v-else-if="data">
      <div class="am-toolbar" style="justify-content: flex-end"><OrgFilter v-model="orgId" width="200px" @change="load" /></div>
      <div class="am-kpi-grid">
        <div class="am-card kpi"><div class="label">资产总数</div><div class="value">{{ data.assetCount }}</div><div class="sub">含历史台账</div></div>
        <div class="am-card kpi"><div class="label">已借出</div><div class="value">{{ data.borrowedCount }}</div><div class="sub">借用中资产</div></div>
        <div class="am-card kpi"><div class="label">已报废</div><div class="value">{{ data.scrappedCount }}</div><div class="sub">待处置复核</div></div>
        <div class="am-card kpi"><div class="label">库存预警</div><div class="value warn">{{ data.stockWarningCount }}</div><div class="sub">低于最低库存</div></div>
      </div>
      <div class="am-chart-grid">
        <div class="am-card">
          <div class="am-card-title">资产状态分布</div>
          <div v-if="!data.byStatus || !Object.keys(data.byStatus).length" class="am-empty">暂无数据</div>
          <div v-else class="bars">
            <div v-for="(count, status) in data.byStatus" :key="status" class="bar-col">
              <div class="bar" :style="{ height: Math.max(12, Math.min(120, Number(count) * 2 + 12)) + 'px' }"></div>
              <div class="bar-label">{{ status }} {{ count }}</div>
            </div>
          </div>
        </div>
        <div class="am-card">
          <div class="am-card-title">快捷入口</div>
          <el-button class="quick" @click="router.push('/assets')">资产登记</el-button>
          <el-button class="quick" @click="router.push('/operations')">借用登记</el-button>
          <el-button class="quick" @click="router.push('/repairs')">维修报修</el-button>
          <el-button class="quick" @click="router.push('/scrap')">报废申请</el-button>
          <div class="summary">
            <div>资产原值合计 <b>{{ formatMoney(data.totalOriginalValue) }}</b></div>
            <div>资产净值合计 <b>{{ formatMoney(data.totalNetValue) }}</b></div>
            <div>库存物资 <b>{{ data.stockItemCount }}</b> 种 / <b>{{ data.stockQuantity }}</b> 件</div>
          </div>
        </div>
      </div>
    </template>
  </div>
</template>

<style scoped>
.am-kpi-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 14px; margin-bottom: 14px; }
.kpi .label { color: var(--am-muted); font-size: 13px; }
.kpi .value { font-size: 28px; font-weight: 700; margin: 8px 0 4px; }
.kpi .value.warn { color: var(--am-warn); }
.kpi .sub { font-size: 12px; color: var(--am-muted); }
.am-chart-grid { display: grid; grid-template-columns: 1.3fr 1fr; gap: 14px; }
.bars { display: flex; align-items: flex-end; gap: 22px; min-height: 150px; padding: 10px 4px 0; }
.bar-col { text-align: center; }
.bar { width: 44px; background: var(--am-brand); border-radius: 5px 5px 0 0; }
.bar-label { margin-top: 8px; font-size: 12px; color: var(--am-muted); }
.quick { margin: 0 8px 10px 0; }
.summary { border-top: 1px solid var(--am-line); margin-top: 10px; padding-top: 12px; line-height: 2; }
</style>
