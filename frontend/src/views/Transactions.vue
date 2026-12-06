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

async function clearAll() {
  await ElMessageBox.confirm('确认清空全部变动记录？', '危险操作', { type: 'warning' })
  try {
    await operationApi.clearTransactions()
    ElMessage.success('已清空')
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
        <el-button v-perm="'asset_edit'" type="danger" @click="clearAll">清空记录</el-button>
      </div>
      <div v-if="loading" class="am-card"><el-skeleton :rows="5" animated /></div>
      <div v-else-if="!rows.length" class="am-empty">暂无变动记录</div>
      <el-table v-else :data="rows" stripe border>
        <el-table-column prop="assetNo" label="资产编号" />
        <el-table-column prop="assetName" label="资产名称" />
        <el-table-column prop="transactionType" label="类型" />
        <el-table-column prop="fromStatus" label="原状态" />
        <el-table-column prop="toStatus" label="新状态" />
        <el-table-column prop="quantity" label="数量" />
        <el-table-column prop="handler" label="经办人" />
        <el-table-column prop="applyDate" label="日期" />
        <el-table-column prop="remark" label="备注" />
      </el-table>
    </div>
  </div>
</template>
