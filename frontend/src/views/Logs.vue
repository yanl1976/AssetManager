<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { systemApi } from '../api'

const router = useRouter()
const logs = ref([])
const keyword = ref('')
const loading = ref(false)

async function load() {
  loading.value = true
  try { logs.value = (await systemApi.logs({ keyword: keyword.value || undefined, size: 200 })).records || [] }
  catch { logs.value = [] } finally { loading.value = false }
}
async function clearLogs() {
  await ElMessageBox.confirm('确认清空所有系统日志？此操作不可恢复。', '警告', { type: 'warning' })
  await ElMessageBox.confirm('再次确认：真的要清空全部日志吗？', '警告', { type: 'warning' })
  try { await systemApi.clearLogs(); ElMessage.success('日志已清空'); load() }
  catch (e) { ElMessage.error(e.message || '清空失败') }
}
function typeTag(type) {
  const m = { LOGIN: 'success', CREATE: 'primary', UPDATE: 'warning', DELETE: 'danger', BORROW: 'info', RETURN: 'info' }
  return m[type] || 'info'
}

onMounted(load)
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <div class="am-toolbar">
        <div class="am-card-title">📑 日志搜索</div><div class="spacer"></div>
        <el-button type="danger" @click="clearLogs">🗑️ 清空日志</el-button>
        <el-button @click="router.push('/system')">⬅️ 返回</el-button>
      </div>
      <div class="am-toolbar">
        <el-button type="primary" size="small">📋 系统日志</el-button>
        <el-input v-model="keyword" placeholder="搜索..." clearable style="width: 240px" @input="load" />
      </div>
      <el-table :data="logs" stripe border>
        <el-table-column prop="createdAt" label="时间" width="170" />
        <el-table-column prop="username" label="操作人" width="120" />
        <el-table-column label="操作类型" width="120"><template #default="{ row }"><el-tag :type="typeTag(row.action)" size="small">{{ row.action || '-' }}</el-tag></template></el-table-column>
        <el-table-column prop="targetName" label="目标" min-width="140" />
        <el-table-column prop="detail" label="详情" min-width="240" show-overflow-tooltip />
      </el-table>
    </div>
  </div>
</template>
