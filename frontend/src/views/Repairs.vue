<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { assetApi, operationApi, publicApi } from '../api'
import { useUserStore } from '../store/user'

const router = useRouter()
const userStore = useUserStore()
const repairs = ref([])
const assets = ref([])
const loading = ref(false)
const keyword = ref('')
const statusFilter = ref('')
const searchResults = ref([])
const isManager = computed(() => ['admin', 'device_manager'].includes(userStore.profile?.role))
const isAdmin = computed(() => userStore.profile?.role === 'admin')

async function load() {
  loading.value = true
  try { repairs.value = await operationApi.repairs({}) } catch { repairs.value = [] } finally { loading.value = false }
}
async function loadAssets() {
  try { assets.value = (await assetApi.page({ current: 1, size: 300 })).records || [] } catch { /* 忽略 */ }
}
function assetLabel(id) {
  const a = assets.value.find(x => String(x.id) === String(id))
  return a ? `${a.assetNo} ${a.name}` : String(id || '-')
}
function statusText(s) { return { pending: '维修中', completed: '已完成', failed: '维修失败' }[s] || s || '-' }
function statusType(s) { return { pending: 'warning', completed: 'success', failed: 'danger' }[s] || 'info' }
function resultFilter(r) {
  const label = { pending: '维修中', completed: '已完成', failed: '维修失败' }
  const map = { '待维修': 'pending', '维修中': 'pending', '已完成': 'completed', '维修失败': 'failed' }
  return !statusFilter.value || label[r.repairResult] === statusFilter.value || r.repairResult === map[statusFilter.value]
}

async function searchAsset() {
  if (!keyword.value) { searchResults.value = []; return }
  try { searchResults.value = (await publicApi.search(keyword.value)).assets || [] } catch { searchResults.value = [] }
}
function pickAsset(a) { router.push(`/repairs/add?asset_id=${a.id}`) }

async function remove(row) {
  await ElMessageBox.confirm('确认删除该维修记录？', '提示', { type: 'warning' })
  try { await operationApi.deleteRepair(row.id); ElMessage.success('已删除'); load() }
  catch (e) { ElMessage.error(e.message || '删除失败') }
}

onMounted(() => { load(); loadAssets() })
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <div class="am-toolbar">
        <div class="am-card-title">🔧 设备维修管理</div><div class="spacer"></div>
        <el-button v-if="isManager" type="primary" @click="router.push('/repairs/add')">新建维修</el-button>
      </div>
      <div class="am-toolbar">
        <el-input v-model="keyword" placeholder="输入资产编号搜索" style="width: 240px" @keyup.enter="searchAsset" />
        <el-button @click="searchAsset">搜索</el-button>
        <el-select v-model="statusFilter" placeholder="全部状态" clearable style="width: 160px">
          <el-option label="待维修" value="待维修" /><el-option label="维修中" value="维修中" />
          <el-option label="已完成" value="已完成" /><el-option label="维修失败" value="维修失败" />
        </el-select>
        <div class="spacer"></div><el-button @click="load">刷新</el-button>
      </div>
      <div v-if="searchResults.length" class="search-dropdown">
        <div v-for="a in searchResults" :key="a.id" @click="pickAsset(a)">{{ a.assetNo }} {{ a.name }}</div>
      </div>
      <el-table :data="repairs.filter(resultFilter)" stripe border>
        <el-table-column prop="assetNo" label="资产编号" min-width="120"><template #default="{ row }">{{ row.assetNo || assetLabel(row.assetId) }}</template></el-table-column>
        <el-table-column label="资产名称" min-width="140"><template #default="{ row }">{{ row.assetName || assets.find(a => a.id === row.assetId)?.name || '-' }}</template></el-table-column>
        <el-table-column prop="repairType" label="维修类型" width="120" />
        <el-table-column prop="repairDate" label="送修日期" width="120" />
        <el-table-column prop="repairCost" label="维修费用" width="110" />
        <el-table-column label="状态" width="100"><template #default="{ row }"><el-tag :type="statusType(row.repairResult)" effect="dark">{{ statusText(row.repairResult) }}</el-tag></template></el-table-column>
        <el-table-column label="操作" width="300" fixed="right">
          <template #default="{ row }">
            <el-button size="small" type="info" @click="router.push(`/repairs/view/${row.id}`)">查看</el-button>
            <el-button v-if="isAdmin || (isManager && row.repairResult === 'pending')" size="small" type="warning" @click="router.push(`/repairs/edit/${row.id}`)">编辑</el-button>
            <el-button v-if="isManager && ['completed','failed'].includes(row.repairResult)" size="small" type="primary" @click="router.push(`/repairs/add?asset_id=${row.assetId}`)">二次维修</el-button>
            <el-button v-if="isAdmin" size="small" type="danger" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>
  </div>
</template>

<style scoped>
.search-dropdown { border: 1px solid var(--am-line); border-radius: 4px; max-height: 180px; overflow: auto; background: var(--am-card); }
.search-dropdown div { padding: 6px 10px; cursor: pointer; }
.search-dropdown div:hover { background: var(--am-bg-hover); }
</style>
