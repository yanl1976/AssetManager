<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { operationApi, assetApi } from '../api'

const router = useRouter()
const rows = ref([])
const assets = ref([])
const status = ref('')
const loading = ref(false)

async function load() {
  loading.value = true
  try {
    const [data, page] = await Promise.all([
      operationApi.exchange({ status: status.value || undefined }),
      assetApi.page({ current: 1, size: 300 }).catch(() => ({ records: [] })),
    ])
    rows.value = data || []
    assets.value = page.records || []
  } catch { rows.value = [] } finally { loading.value = false }
}

function assetLabel(ids) {
  if (!ids) return '-'
  const list = String(ids).split(',')
  const labels = list.map(id => {
    const a = assets.value.find(x => String(x.id) === String(id))
    return a ? `${a.assetNo} ${a.name}` : `#${id}`
  })
  return labels.join('、')
}
function statusText(s) {
  return { pending: '待审批', approved: '已通过', rejected: '已拒绝' }[s] || s || '-'
}
function statusType(s) {
  return { pending: 'warning', approved: 'success', rejected: 'danger' }[s] || 'info'
}

onMounted(load)
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <div class="am-toolbar">
        <div class="am-card-title">以旧换新申请列表</div>
        <div class="spacer"></div>
        <el-select v-model="status" placeholder="全部状态" clearable style="width: 180px" @change="load">
          <el-option label="待审批" value="pending" /><el-option label="已通过" value="approved" /><el-option label="已拒绝" value="rejected" />
        </el-select>
        <el-button @click="load">刷新</el-button>
      </div>
      <div v-if="loading" class="am-card"><el-skeleton :rows="4" animated /></div>
      <div v-else-if="!rows.length" class="am-empty">暂无以旧换新申请</div>
      <el-table v-else :data="rows" stripe border>
        <el-table-column prop="applicant" label="申请人" width="110" />
        <el-table-column prop="applyDate" label="申请日期" width="120" />
        <el-table-column label="旧工具" min-width="160"><template #default="{ row }">{{ assetLabel(row.oldAssetIds || row.oldAssetId) }}</template></el-table-column>
        <el-table-column prop="oldWearLevel" label="磨损等级" width="110" />
        <el-table-column label="新工具" min-width="160"><template #default="{ row }">{{ assetLabel(row.newAssetId) }}</template></el-table-column>
        <el-table-column label="新物资" min-width="120"><template #default="{ row }">{{ row.newItemName || assetLabel(row.newItemIds) }}</template></el-table-column>
        <el-table-column prop="reason" label="更换原因" min-width="160" show-overflow-tooltip />
        <el-table-column label="状态" width="100"><template #default="{ row }"><el-tag :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag></template></el-table-column>
        <el-table-column label="操作" width="120" fixed="right">
          <template #default="{ row }">
            <el-button v-if="row.status === 'pending'" v-perm="'tool_exchange'" link type="primary" @click="router.push(`/tool/exchange/review/${row.id}`)">审批</el-button>
            <el-button link type="info" @click="router.push(`/tool/exchange/review/${row.id}`)">查看</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>
  </div>
</template>
