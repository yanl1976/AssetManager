<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { systemApi } from '../api'
import { useUserStore } from '../store/user'

const userStore = useUserStore()
const route = useRoute()
const isAdmin = computed(() => userStore.profile.role === 'admin')
const tab = ref(route.meta.tab || 'info')
const info = ref({})
const version = ref({})
const users = ref([])
const roles = ref([])
const logs = ref([])
const configs = ref([])
const settings = ref([])
const backups = ref([])
const schedule = ref({ enabled: false, time: '02:00' })
const loading = ref(false)
const userDialog = ref(false)
const userForm = ref({})

async function load() {
  loading.value = true
  try {
    const [i, v, r] = await Promise.all([systemApi.info(), systemApi.version(), systemApi.roles()])
    info.value = i; version.value = v; roles.value = r || []
    const rest = await Promise.allSettled([systemApi.users(), systemApi.logs({ current: 1, size: 50 }), systemApi.configs(), systemApi.settings(), systemApi.backups(), systemApi.backupSchedule()])
    users.value = rest[0].status === 'fulfilled' ? rest[0].value : []
    logs.value = rest[1].status === 'fulfilled' ? (rest[1].value.records || []) : []
    configs.value = rest[2].status === 'fulfilled' ? rest[2].value : []
    settings.value = rest[3].status === 'fulfilled' ? rest[3].value : []
    backups.value = rest[4].status === 'fulfilled' ? rest[4].value : []
    schedule.value = rest[5].status === 'fulfilled' ? rest[5].value : schedule.value
  } catch (error) {
    ElMessage.error(error.message || '加载失败')
  } finally { loading.value = false }
}

function openUser(row) { userForm.value = row ? { ...row, password: '' } : { role: 'user', status: 'active' }; userDialog.value = true }

async function saveUser() {
  if (!userForm.value.username) { ElMessage.warning('用户名必填'); return }
  try {
    if (userForm.value.id) await systemApi.updateUser(userForm.value.id, userForm.value)
    else await systemApi.createUser(userForm.value)
    ElMessage.success('保存成功')
    userDialog.value = false
    load()
  } catch (error) { ElMessage.error(error.message || '保存失败') }
}

async function removeUser(row) {
  await ElMessageBox.confirm('确认删除该用户？', '提示', { type: 'warning' })
  await systemApi.deleteUser(row.id)
  ElMessage.success('已删除')
  load()
}

async function saveConfig(row) {
  try { await systemApi.saveConfig(row); ElMessage.success('已保存') }
  catch (error) { ElMessage.error(error.message || '保存失败') }
}

async function saveSetting(row) {
  try { await systemApi.saveSetting(row); ElMessage.success('已保存') }
  catch (error) { ElMessage.error(error.message || '保存失败') }
}

async function saveDisplaySettings() {
  try {
    await Promise.all([
      systemApi.saveSetting({ settingKey: 'theme', settingValue: userStore.theme }),
      systemApi.saveSetting({ settingKey: 'page_size', settingValue: String(userStore.pageSize) }),
    ])
    ElMessage.success('显示设置已保存')
  } catch (error) { ElMessage.error(error.message || '保存失败') }
}

async function createBackup() {
  try {
    const result = await systemApi.createBackup()
    ElMessage.success(`备份完成：${result.fileName}（宿主机路径：${result.hostPath}）`)
    load()
  } catch (error) { ElMessage.error(error.message || '备份失败') }
}

async function downloadBackup(row) {
  try {
    const blob = await systemApi.downloadBackup(row.fileName)
    const url = URL.createObjectURL(blob)
    const a = document.createElement('a')
    a.href = url
    a.download = row.fileName
    a.click()
    URL.revokeObjectURL(url)
  } catch (error) { ElMessage.error(error.message || '下载失败') }
}

async function restoreBackup(row) {
  await ElMessageBox.confirm(`确认用 ${row.fileName} 覆盖当前数据？此操作不可撤销。`, '危险操作', { type: 'warning' })
  try {
    const result = await systemApi.restoreBackup(row.fileName)
    ElMessage.success(`恢复完成：${result.restoredTables} 表 / ${result.restoredRows} 行`)
  } catch (error) { ElMessage.error(error.message || '恢复失败') }
}

async function removeBackup(row) {
  await ElMessageBox.confirm(`确认删除备份 ${row.fileName}？`, '提示', { type: 'warning' })
  try {
    await systemApi.deleteBackup(row.fileName)
    ElMessage.success('已删除')
    load()
  } catch (error) { ElMessage.error(error.message || '删除失败') }
}

async function saveSchedule() {
  try {
    await systemApi.saveBackupSchedule(schedule.value)
    ElMessage.success('定时策略已保存')
  } catch (error) { ElMessage.error(error.message || '保存失败') }
}

watch(() => route.meta.tab, (t) => { if (t) tab.value = t })

onMounted(load)
</script>

<template>
  <div class="am-page">
    <div v-if="loading" class="am-card"><el-skeleton :rows="6" animated /></div>
    <div v-else class="am-card">
      <el-tabs v-model="tab">
        <el-tab-pane label="系统信息" name="info">
          <el-descriptions :column="2" border>
            <el-descriptions-item label="系统名称">{{ info.systemName }}</el-descriptions-item>
            <el-descriptions-item label="版本">{{ version.version }}</el-descriptions-item>
            <el-descriptions-item label="附件宿主机目录">{{ info.uploadHostDir }}</el-descriptions-item>
            <el-descriptions-item label="备份宿主机目录">{{ info.backupHostDir }}</el-descriptions-item>
          </el-descriptions>
          <div class="am-muted" style="margin-top: 12px">界面展示的路径均为宿主机可访问路径，非容器内路径。</div>
        </el-tab-pane>
        <el-tab-pane label="用户与角色" name="users">
          <div class="am-toolbar"><el-button v-if="isAdmin" type="primary" @click="openUser(null)">新增用户</el-button></div>
          <el-table :data="users" stripe border size="small">
            <el-table-column prop="username" label="用户名" />
            <el-table-column prop="name" label="姓名" />
            <el-table-column prop="role" label="角色" />
            <el-table-column prop="status" label="状态" />
            <el-table-column prop="manageOrgIds" label="组织范围" min-width="150" />
            <el-table-column label="操作" width="130" v-if="isAdmin"><template #default="{ row }"><el-button link type="primary" @click="openUser(row)">编辑</el-button><el-button link type="danger" @click="removeUser(row)">删除</el-button></template></el-table-column>
          </el-table>
          <div class="am-card-title" style="margin-top: 18px">角色清单</div>
          <el-table :data="roles" stripe border size="small"><el-table-column prop="name" label="角色" /><el-table-column prop="description" label="说明" /><el-table-column prop="permissions" label="权限" /></el-table>
        </el-tab-pane>
        <el-tab-pane label="配置与设置" name="configs">
          <div class="am-toolbar">
            <span>主题</span>
            <el-select v-model="userStore.theme" style="width: 140px"><el-option label="简" value="simple" /><el-option label="商" value="business" /><el-option label="标" value="standard" /><el-option label="深色" value="dark" /></el-select>
            <span>分页大小</span>
            <el-input-number v-model="userStore.pageSize" :min="5" :max="200" style="width: 140px" />
            <el-button v-if="isAdmin" @click="saveDisplaySettings">保存显示设置</el-button>
          </div>
          <div class="am-card-title">系统配置</div>
          <el-table :data="configs" stripe border size="small">
            <el-table-column prop="configKey" label="键" />
            <el-table-column label="值" min-width="180"><template #default="{ row }"><el-input v-if="isAdmin" v-model="row.configValue" size="small" /><span v-else>{{ row.configValue }}</span></template></el-table-column>
            <el-table-column prop="description" label="说明" />
            <el-table-column label="操作" width="90" v-if="isAdmin"><template #default="{ row }"><el-button link type="primary" @click="saveConfig(row)">保存</el-button></template></el-table-column>
          </el-table>
          <div class="am-card-title" style="margin-top: 18px">系统设置</div>
          <el-table :data="settings" stripe border size="small">
            <el-table-column prop="settingKey" label="键" />
            <el-table-column label="值" min-width="180"><template #default="{ row }"><el-input v-if="isAdmin" v-model="row.settingValue" size="small" /><span v-else>{{ row.settingValue }}</span></template></el-table-column>
            <el-table-column label="操作" width="90" v-if="isAdmin"><template #default="{ row }"><el-button link type="primary" @click="saveSetting(row)">保存</el-button></template></el-table-column>
          </el-table>
        </el-tab-pane>
        <el-tab-pane label="操作日志" name="logs">
          <el-table :data="logs" stripe border size="small">
            <el-table-column prop="createdAt" label="时间" width="170" /><el-table-column prop="username" label="用户" />
            <el-table-column prop="action" label="动作" /><el-table-column prop="targetName" label="对象" />
            <el-table-column prop="detail" label="详情" min-width="180" /><el-table-column prop="ipAddress" label="IP" />
          </el-table>
        </el-tab-pane>
        <el-tab-pane label="备份" name="backups">
          <div class="am-toolbar">
            <el-button v-if="isAdmin" type="primary" @click="createBackup">立即备份</el-button>
            <div class="spacer"></div>
            <template v-if="isAdmin">
              <el-switch v-model="schedule.enabled" active-text="定时备份" />
              <el-time-picker v-model="schedule.time" format="HH:mm" value-format="HH:mm" placeholder="备份时间" style="width: 150px; margin: 0 10px" />
              <el-button @click="saveSchedule">保存策略</el-button>
            </template>
          </div>
          <div v-if="!backups.length" class="am-empty">暂无备份文件</div>
          <el-table v-else :data="backups" stripe border size="small">
            <el-table-column prop="fileName" label="文件名" min-width="200" /><el-table-column prop="hostPath" label="宿主机路径" min-width="260" />
            <el-table-column prop="sizeBytes" label="大小(字节)" /><el-table-column prop="createdAt" label="创建时间" />
            <el-table-column label="操作" width="180" v-if="isAdmin">
              <template #default="{ row }">
                <el-button link type="primary" @click="downloadBackup(row)">下载</el-button>
                <el-button link type="warning" @click="restoreBackup(row)">恢复</el-button>
                <el-button link type="danger" @click="removeBackup(row)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </div>

    <el-dialog v-model="userDialog" title="用户编辑" width="520px">
      <el-form :model="userForm" label-width="100px">
        <el-form-item label="用户名"><el-input v-model="userForm.username" /></el-form-item>
        <el-form-item label="姓名"><el-input v-model="userForm.name" /></el-form-item>
        <el-form-item :label="userForm.id ? '新密码' : '初始密码'"><el-input v-model="userForm.password" type="password" show-password /></el-form-item>
        <el-form-item label="角色"><el-select v-model="userForm.role" style="width: 100%"><el-option v-for="r in roles" :key="r.id" :label="r.name" :value="r.name" /></el-select></el-form-item>
        <el-form-item label="状态"><el-select v-model="userForm.status" style="width: 100%"><el-option label="active" value="active" /><el-option label="disabled" value="disabled" /></el-select></el-form-item>
        <el-form-item label="组织范围"><el-input v-model="userForm.manageOrgIds" placeholder="逗号分隔的ID" /></el-form-item>
        <el-form-item label="分类范围"><el-input v-model="userForm.manageCategoryIds" placeholder="逗号分隔的ID" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="userDialog = false">取消</el-button><el-button type="primary" @click="saveUser">保存</el-button></template>
    </el-dialog>
  </div>
</template>
