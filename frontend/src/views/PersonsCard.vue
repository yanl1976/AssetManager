<script setup>
import { computed, ref } from 'vue'
import { operationApi, publicApi } from '../api'

const keyword = ref('')
const persons = ref([])
const selected = ref(null)
const assets = ref([])
const personTx = ref([])
const loading = ref(false)

async function search() {
  loading.value = true
  try {
    const data = await publicApi.search(keyword.value)
    persons.value = data.persons || []
  } catch { persons.value = [] } finally { loading.value = false }
}

async function select(person) {
  selected.value = person
  try { assets.value = await publicApi.personAssets(person.name) } catch { assets.value = [] }
  try { personTx.value = await operationApi.transactions({ keyword: person.name }) } catch { personTx.value = [] }
}
function printCard() { window.print() }
function personOf(tx) {
  const t = tx.transactionType
  if (t === '借用' || t === '转让' || t === '维修领用') return tx.toUser || '-'
  return tx.fromUser || tx.toUser || '-'
}
function personDept(tx) {
  return (['借用', '转让', '维修领用'].includes(tx.transactionType) ? tx.toDept : tx.fromDept) || '-'
}
const stats = computed(() => ({ total: persons.value.length, withAssets: persons.value.filter(p => p.assetCount > 0).length, assets: persons.value.reduce((s, p) => s + (Number(p.assetCount) || 0), 0) }))
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <h2>员工卡片 - 资产查询</h2>
      <div class="stat-row">
        <div class="stat-card"><div class="stat-label">人员总数</div><div class="stat-value">{{ stats.total }}</div></div>
        <div class="stat-card"><div class="stat-label">有领用设备的人员</div><div class="stat-value">{{ stats.withAssets }}</div></div>
        <div class="stat-card"><div class="stat-label">领用设备总数</div><div class="stat-value">{{ stats.assets }}</div></div>
      </div>
      <div class="am-toolbar">
        <el-input v-model="keyword" placeholder="姓名 / 工号" clearable style="width: 260px" @keyup.enter="search" />
        <el-button type="primary" @click="search">查询</el-button>
      </div>
      <div v-if="loading" class="am-card"><el-skeleton :rows="4" animated /></div>
      <div v-else-if="!persons.length" class="am-empty">暂无人员</div>
      <el-table v-else :data="persons" stripe border>
        <el-table-column prop="name" label="姓名" />
        <el-table-column prop="jobNumber" label="工号" />
        <el-table-column prop="dept" label="部门" />
        <el-table-column prop="position" label="职位" />
        <el-table-column label="操作" width="90"><template #default="{ row }"><el-button link type="primary" @click="select(row)">查看卡片</el-button></template></el-table-column>
      </el-table>
    </div>

    <div v-if="selected" class="am-card">
      <div class="am-toolbar">
        <div class="am-card-title">{{ selected.name }} 的领用设备</div>
        <div class="spacer"></div>
        <el-button @click="printCard">打印卡片</el-button>
      </div>
      <div class="am-muted">组织：{{ selected.orgName || '-' }}　部门：{{ selected.dept || '-' }}　职位：{{ selected.position || '-' }}</div>
      <el-table :data="assets" stripe border style="margin-top: 12px">
        <el-table-column prop="assetNo" label="编号" />
        <el-table-column prop="name" label="名称" />
        <el-table-column prop="model" label="型号" />
        <el-table-column prop="quantity" label="数量" />
        <el-table-column prop="registerDate" label="领用时间" />
        <el-table-column prop="status" label="状态" />
      </el-table>
      <div class="am-card-title" style="margin-top: 18px">📜 {{ selected.name }} 的变动记录（含维修）</div>
      <div v-if="!personTx.length" class="am-empty">暂无变动记录</div>
      <el-table v-else :data="personTx" stripe border size="small">
        <el-table-column label="日期" width="120"><template #default="{ row }">{{ row.handleDate || row.applyDate || '-' }}</template></el-table-column>
        <el-table-column prop="assetNo" label="资产编号" min-width="120" />
        <el-table-column prop="assetName" label="资产名称" min-width="130" />
        <el-table-column prop="transactionType" label="类型" width="90" />
        <el-table-column prop="fromStatus" label="原状态" width="90" />
        <el-table-column prop="toStatus" label="新状态" width="90" />
        <el-table-column label="借用人/归还人" min-width="110"><template #default="{ row }">{{ personOf(row) }}</template></el-table-column>
        <el-table-column label="所在部门" min-width="120"><template #default="{ row }">{{ personDept(row) }}</template></el-table-column>
        <el-table-column prop="handler" label="操作人" width="100" />
        <el-table-column prop="remark" label="备注" min-width="130" />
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
