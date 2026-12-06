<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { genericApi, systemApi } from '../api'
import { useUserStore } from '../store/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const tab = ref('cards')
const isAdmin = computed(() => userStore.profile?.role === 'admin')
const info = ref({})
const configs = ref([])
const settings = ref([])
const statuses = ref([])
const statusVisible = ref(false)
const statusForm = ref({})
const codeRulesVisible = ref(false)
const initVisible = ref(false)
const initForm = ref({ password: '', items: [] })

const entries = [
  { icon: '🏗️', label: '组织架构', desc: '组织结构与人员管理', color: '#0d6efd', path: '/organizations' },
  { icon: '🏷️', label: '资产分类', desc: '设备分类管理', color: '#fd7e14', path: '/asset-categories' },
  { icon: '📊', label: '资产状态', desc: '资产状态参数管理', color: '#20c997', action: 'status' },
  { icon: '📋', label: '变动记录', desc: '资产领用归还记录', color: '#6610f2', path: '/transactions' },
  { icon: '⚙️', label: '用户管理', desc: '用户权限管理', color: '#e83e8c', path: '/users' },
  { icon: '💾', label: '数据备份', desc: '系统数据备份与恢复', color: '#198754', path: '/backup' },
  { icon: '📑', label: '操作日志', desc: '系统操作记录查询', color: '#0dcaf0', path: '/logs' },
  { icon: '🔃', label: '服务重启', desc: '重启资产管理服务', color: '#ffc107', disabled: true, tip: '容器化部署后已禁用在线重启，请按发布流程由运维处理。' },
  { icon: '🏷️', label: '编码规则', desc: '资产编号编码规则', color: '#fd7e14', path: '/code-rules' },
  { icon: '🗑️', label: '系统初始化', desc: '清除系统数据', color: '#dc3545', action: 'init' },
]
const initItems = [
  { label: '资产数据', value: 'assets' }, { label: '变动记录数据', value: 'transactions' },
  { label: '维修记录数据', value: 'repairs' }, { label: '报废申请', value: 'scrap' },
  { label: '以旧换新', value: 'exchange' }, { label: '库存物资', value: 'stock' },
  { label: '出入库记录', value: 'stock_records' }, { label: '人员数据', value: 'persons' },
  { label: '组织架构数据', value: 'organizations' },
  { label: '全部业务数据（保留用户和基础配置）', value: 'all' },
]

async function load() {
  try {
    const [i, c, s, st] = await Promise.all([
      systemApi.info(), systemApi.configs(), systemApi.settings(),
      genericApi.list('asset-statuses').catch(() => []),
    ])
    info.value = i || {}; configs.value = c || []; settings.value = s || []; statuses.value = st || []
  } catch { /* 请求层已提示 */ }
}

function openEntry(e) {
  if (e.disabled) { ElMessage.info(e.tip || '该功能当前不可用'); return }
  if (e.action === 'status') { statusForm.value = {}; statusVisible.value = true }
  else if (e.action === 'init') { initForm.value = { password: '', items: [] }; initVisible.value = true }
  else if (e.path) router.push(e.path)
}

async function saveStatus() {
  if (!statusForm.value.name) { ElMessage.warning('状态名称必填'); return }
  try {
    if (statusForm.value.id) await genericApi.update('asset-statuses', statusForm.value.id, statusForm.value)
    else await genericApi.create('asset-statuses', statusForm.value)
    ElMessage.success('已保存'); statusVisible.value = false; load()
  } catch (e) { ElMessage.error(e.message || '保存失败') }
}
async function removeStatus(row) {
  await ElMessageBox.confirm('确认删除该状态？', '提示', { type: 'warning' })
  try { await genericApi.remove('asset-statuses', row.id); ElMessage.success('已删除'); load() }
  catch (e) { ElMessage.error(e.message || '删除失败') }
}
async function doInit() {
  if (!isAdmin.value) { ElMessage.error('仅管理员可执行初始化'); return }
  if (!initForm.value.password) { ElMessage.warning('请输入管理员密码'); return }
  await ElMessageBox.confirm('初始化将清空所选业务数据（变动记录将作废保留，其余不可恢复），确认继续？', '警告', { type: 'warning' })
  try {
    await systemApi.systemInit(initForm.value)
    ElMessage.success('初始化完成'); initVisible.value = false; load()
  } catch (e) { ElMessage.error(e.message || '初始化失败') }
}

onMounted(() => { load(); if (route.meta.tab) tab.value = route.meta.tab })
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <div class="am-toolbar"><div class="am-card-title">⚙️ 系统管理</div><div class="spacer"></div><el-button @click="load">刷新</el-button></div>

      <div class="system-grid">
        <div
          v-for="e in entries"
          :key="e.label"
          class="system-card"
          :class="{ disabled: e.disabled }"
          @click="openEntry(e)"
        >
          <div class="icon-box" :style="{ background: e.color }">{{ e.icon }}</div>
          <div class="system-card-title">{{ e.label }}</div>
          <div class="system-card-desc">{{ e.desc }}</div>
        </div>
      </div>

      <div class="am-card-title" style="margin-top: 18px">系统信息</div>
      <el-descriptions :column="2" border>
        <el-descriptions-item label="系统名称">{{ info.systemName || '企业资产管理系统' }}</el-descriptions-item>
        <el-descriptions-item label="版本">{{ info.version || '-' }}</el-descriptions-item>
        <el-descriptions-item label="当前用户">{{ userStore.profile?.name || '-' }}</el-descriptions-item>
        <el-descriptions-item label="角色">{{ userStore.profile?.role || '-' }}</el-descriptions-item>
      </el-descriptions>

      <template v-if="isAdmin">
        <div class="am-card-title" style="margin-top: 18px">系统配置</div>
        <el-table :data="configs" stripe border size="small">
          <el-table-column prop="configKey" label="键" />
          <el-table-column label="值" min-width="180"><template #default="{ row }"><el-input v-model="row.configValue" size="small" /></template></el-table-column>
          <el-table-column prop="description" label="说明" />
          <el-table-column label="操作" width="90"><template #default="{ row }"><el-button link type="primary" @click="systemApi.saveConfig(row).then(() => ElMessage.success('已保存'))">保存</el-button></template></el-table-column>
        </el-table>
        <div class="am-card-title" style="margin-top: 18px">系统设置</div>
        <el-table :data="settings" stripe border size="small">
          <el-table-column prop="settingKey" label="键" />
          <el-table-column label="值" min-width="180"><template #default="{ row }"><el-input v-model="row.settingValue" size="small" /></template></el-table-column>
          <el-table-column label="操作" width="90"><template #default="{ row }"><el-button link type="primary" @click="systemApi.saveSetting(row).then(() => ElMessage.success('已保存'))">保存</el-button></template></el-table-column>
        </el-table>
      </template>
    </div>

    <el-dialog v-model="statusVisible" title="资产状态管理" width="640px">
      <div class="am-toolbar"><div class="spacer"></div><el-button type="primary" @click="statusForm = { backgroundColor: '#e2e6ea', textColor: '#000000', sortOrder: 0 }">新增状态</el-button></div>
      <el-table :data="statuses" stripe border size="small">
        <el-table-column type="index" label="序号" width="55" />
        <el-table-column prop="name" label="状态名称" /><el-table-column prop="code" label="编码" />
        <el-table-column label="颜色预览"><template #default="{ row }"><el-tag :style="{ background: row.backgroundColor, color: row.textColor }">{{ row.name }}</el-tag></template></el-table-column>
        <el-table-column prop="sortOrder" label="排序" width="70" />
        <el-table-column label="操作" width="130"><template #default="{ row }"><el-button link type="primary" @click="statusForm = { ...row }">编辑</el-button><el-button link type="danger" @click="removeStatus(row)">删除</el-button></template></el-table-column>
      </el-table>
      <el-divider />
      <el-form :model="statusForm" label-width="90px" :inline="true">
        <el-form-item label="状态名称 *"><el-input v-model="statusForm.name" style="width: 160px" /></el-form-item>
        <el-form-item label="状态编码 *"><el-input v-model="statusForm.code" placeholder="如: INSTOCK" style="width: 160px" /></el-form-item>
        <el-form-item label="描述"><el-input v-model="statusForm.description" style="width: 160px" /></el-form-item>
        <el-form-item label="背景色"><el-color-picker v-model="statusForm.backgroundColor" /></el-form-item>
        <el-form-item label="文字色"><el-color-picker v-model="statusForm.textColor" /></el-form-item>
        <el-form-item label="排序"><el-input-number v-model="statusForm.sortOrder" :min="0" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="statusVisible = false">取消</el-button><el-button type="primary" @click="saveStatus">保存</el-button></template>
    </el-dialog>

    <el-dialog v-model="initVisible" title="系统初始化" width="560px">
      <div class="am-error">仅管理员可执行；必须输入当前管理员密码确认。变动记录将作废保留，其余数据不可恢复。</div>
      <el-checkbox-group v-model="initForm.items">
        <el-checkbox v-for="i in initItems" :key="i.value" :value="i.value" style="display: block; margin: 6px 0">{{ i.label }}</el-checkbox>
      </el-checkbox-group>
      <el-form label-width="100px" style="margin-top: 12px"><el-form-item label="管理员密码"><el-input v-model="initForm.password" type="password" /></el-form-item></el-form>
      <template #footer><el-button @click="initVisible = false">取消</el-button><el-button type="danger" @click="doInit">确认初始化</el-button></template>
    </el-dialog>
  </div>
</template>

<style scoped>
.system-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(180px, 1fr));
  gap: 16px;
  margin: 14px 0 20px;
}
.system-card {
  border: 1px solid #e0e0e0;
  border-radius: 8px;
  padding: 20px 12px;
  text-align: center;
  cursor: pointer;
  background: var(--am-card);
  transition: all .3s;
}
.system-card:hover {
  transform: translateY(-5px);
  box-shadow: 0 4px 15px rgba(0,0,0,.1);
  border-color: #667eea;
}
.system-card.disabled { opacity: .68; }
.icon-box {
  width: 60px;
  height: 60px;
  border-radius: 50%;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  font-size: 24px;
}
.system-card-title { margin-top: 12px; color: #333; font-size: 15px; font-weight: 700; }
.system-card:hover .system-card-title { color: #667eea; }
.system-card-desc { margin-top: 4px; color: #909399; font-size: 12px; }
@media (max-width: 1100px) {
  .system-grid { grid-template-columns: repeat(2, minmax(180px, 1fr)); }
}
@media (max-width: 640px) {
  .system-grid { grid-template-columns: 1fr; }
}
</style>
