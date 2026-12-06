<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { operationApi } from '../api'

const rows = ref([])
const keyword = ref('')
const loading = ref(false)

async function load() {
  loading.value = true
  try { rows.value = await operationApi.transactions({ keyword: keyword.value || undefined }) }
  catch { rows.value = [] } finally { loading.value = false }
}

function personOf(tx) {
  const t = tx.transactionType
  if (['借用', '转让', '维修领用'].includes(t)) return tx.toUser || '-'
  if (t === '归还') {
    const to = tx.toUser || ''
    return to ? `${tx.fromUser || '-'} → ${to}` : (tx.fromUser || '-')
  }
  if (['送修', '维修'].includes(t)) return tx.fromUser || '-'
  return tx.toUser || tx.fromUser || '-'
}
function deptOf(tx) {
  const t = tx.transactionType
  if (t === '归还') {
    const to = tx.toDept || ''
    return to ? `${tx.fromDept || '-'} → ${to}` : (tx.fromDept || '-')
  }
  return (['借用', '转让', '维修领用'].includes(t) ? tx.toDept : tx.fromDept) || '-'
}
function typeTag(t) {
  return { '借用': 'primary', '归还': 'success', '转让': 'warning', '报废': 'danger', '送修': 'warning', '维修': 'info', '维修入库': 'success' }[t] || 'info'
}

function exportCsv() {
  const header = ['资产编号', '资产名称', '类型', '原状态', '新状态', '数量', '借用人/归还人', '所在部门', '经办人', '日期', '备注']
  const lines = [header.join(',')]
  rows.value.forEach(r => {
    const cell = (v) => `"${String(v ?? '').replace(/"/g, '""')}"`
    lines.push([r.assetNo, r.assetName, r.transactionType, r.fromStatus, r.toStatus, r.quantity, personOf(r), deptOf(r), r.handler, r.handleDate || r.applyDate, r.remark].map(cell).join(','))
  })
  const blob = new Blob(['\ufeff' + lines.join('\n')], { type: 'text/csv;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = `变动记录_${new Date().toISOString().slice(0, 10)}.csv`
  a.click()
  URL.revokeObjectURL(url)
}

async function clearAll() {
  await ElMessageBox.confirm('确认作废全部变动记录？原记录将保留但不再显示，资产状态不受影响。', '危险操作', { type: 'warning' })
  try {
    await operationApi.clearTransactions()
    ElMessage.success('已作废')
    load()
  } catch (error) { ElMessage.error(error.message || '清空失败') }
}

onMounted(load)
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <div class="am-toolbar">
        <el-input v-model="keyword" placeholder="资产编号 / 类型 / 经办人" clearable style="width: 280px" @keyup.enter="load" />
        <el-button @click="load">查询</el-button>
        <el-button @click="keyword = ''; load()">清除</el-button>
        <div class="spacer"></div>
        <el-button @click="exportCsv">导出 CSV</el-button>
        <el-button v-perm="'asset_edit'" type="danger" @click="clearAll">作废记录</el-button>
      </div>
      <div v-if="loading" class="am-card"><el-skeleton :rows="5" animated /></div>
      <div v-else-if="!rows.length" class="am-empty">暂无变动记录</div>
      <el-table v-else :data="rows" stripe border>
        <el-table-column prop="assetNo" label="资产编号" />
        <el-table-column prop="assetName" label="资产名称" />
        <el-table-column label="类型"><template #default="{ row }"><el-tag :type="typeTag(row.transactionType)" effect="dark" size="small">{{ row.transactionType }}</el-tag></template></el-table-column>
        <el-table-column prop="fromStatus" label="原状态" />
        <el-table-column prop="toStatus" label="新状态" />
        <el-table-column prop="quantity" label="数量" />
        <el-table-column label="借用人/归还人" min-width="150"><template #default="{ row }">{{ personOf(row) }}</template></el-table-column>
        <el-table-column label="所在部门" min-width="150"><template #default="{ row }">{{ deptOf(row) }}</template></el-table-column>
        <el-table-column prop="handler" label="经办人" />
        <el-table-column label="日期"><template #default="{ row }">{{ row.handleDate || row.applyDate || '-' }}</template></el-table-column>
        <el-table-column prop="remark" label="备注" />
      </el-table>
    </div>
  </div>
</template>
