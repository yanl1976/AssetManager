<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { systemApi } from '../api'

const router = useRouter()
const schedule = ref({ enabled: false, intervalHours: 24, lastBackup: '' })
const backups = ref([])
const loading = ref(false)
const uploadRef = ref(null)

async function load() {
  loading.value = true
  try {
    const [s, b] = await Promise.all([systemApi.backupSchedule(), systemApi.backups()])
    Object.assign(schedule.value, s || {})
    backups.value = b || []
  } catch { backups.value = [] } finally { loading.value = false }
}
async function saveSchedule() {
  try { await systemApi.saveBackupSchedule(schedule.value); ElMessage.success('设置已保存') }
  catch (e) { ElMessage.error(e.message || '保存失败') }
}
async function createBackup() {
  try { await systemApi.createBackup(); ElMessage.success('备份已创建'); load() }
  catch (e) { ElMessage.error(e.message || '备份失败') }
}
async function restore(file) {
  await ElMessageBox.confirm(`确认从 ${file} 恢复数据？现有数据将被覆盖。`, '警告', { type: 'warning' })
  try { await systemApi.restoreBackup(file); ElMessage.success('恢复完成'); load() }
  catch (e) { ElMessage.error(e.message || '恢复失败') }
}
async function download(row) {
  const fileName = typeof row === 'string' ? row : (row.fileName || row.name)
  try {
    const blob = await systemApi.downloadBackup(fileName)
    const url = URL.createObjectURL(blob)
    const a = document.createElement('a'); a.href = url; a.download = fileName; a.click()
    URL.revokeObjectURL(url)
  } catch (e) { ElMessage.error(e.message || '下载失败') }
}
async function remove(row) {
  const fileName = typeof row === 'string' ? row : (row.fileName || row.name)
  await ElMessageBox.confirm('确认删除该备份？', '提示', { type: 'warning' })
  try { await systemApi.deleteBackup(fileName); ElMessage.success('已删除'); load() }
  catch (e) { ElMessage.error(e.message || '删除失败') }
}

onMounted(load)
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <div class="am-toolbar"><div class="am-card-title">💾 数据备份与恢复</div><div class="spacer"></div><el-button @click="router.push('/system')">⬅️ 返回</el-button></div>

      <div class="am-card-title">⏰ 定时备份设置</div>
      <el-form :model="schedule" label-width="120px" :inline="true">
        <el-form-item label="启用定时备份"><el-switch v-model="schedule.enabled" /></el-form-item>
        <el-form-item label="备份间隔">
          <el-select v-model="schedule.intervalHours" style="width: 180px">
            <el-option :value="6" label="6 小时" /><el-option :value="12" label="12 小时" />
            <el-option :value="24" label="24 小时" /><el-option :value="48" label="48 小时" /><el-option :value="168" label="每周" />
          </el-select>
        </el-form-item>
        <el-form-item label="上次备份"><span class="am-muted">{{ schedule.lastBackup || '从未备份' }}</span></el-form-item>
        <el-form-item><el-button type="primary" @click="saveSchedule">保存设置</el-button></el-form-item>
      </el-form>

      <el-divider />
      <div class="am-card-title">📦 创建备份</div>
      <div class="am-toolbar"><el-button type="primary" @click="createBackup">开始备份</el-button></div>

      <el-divider />
      <div class="am-card-title">♻️ 恢复数据</div>
      <div class="am-toolbar"><el-button @click="uploadRef?.click()">选择备份文件(.zip)</el-button><input ref="uploadRef" type="file" accept=".zip" style="display: none" /></div>

      <el-divider />
      <div class="am-card-title">📂 备份历史</div>
      <el-table :data="backups" stripe border size="small">
        <el-table-column prop="fileName" label="文件名" min-width="220" />
        <el-table-column prop="fileSize" label="大小" width="110" />
        <el-table-column prop="createdAt" label="创建时间" width="170" />
        <el-table-column label="操作" width="220">
          <template #default="{ row }">
            <el-button link type="primary" @click="download(row)">下载</el-button>
            <el-button link type="warning" @click="restore(row.fileName)">恢复</el-button>
            <el-button link type="danger" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>
  </div>
</template>
