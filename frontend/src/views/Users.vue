<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { genericApi, systemApi } from '../api'

const router = useRouter()
const users = ref([])
const orgs = ref([])
const categories = ref([])
const roles = ref([])
const loading = ref(false)
const dialogVisible = ref(false)
const editing = ref(false)
const form = ref({})

const PERMISSIONS = [
  { label: '新增资产', value: 'asset_add' }, { label: '修改资产', value: 'asset_edit' },
  { label: '资产导出', value: 'assets_export' }, { label: '资产导入', value: 'assets_import' },
  { label: '资产借用', value: 'asset_borrow' }, { label: '资产归还', value: 'asset_return' },
  { label: '资产报废', value: 'asset_scrap' }, { label: '报废申请', value: 'scrap_list' },
  { label: '工具以旧换新', value: 'tool_exchange' }, { label: '设备维修', value: 'repair_list' },
  { label: '物资入库', value: 'stock_in' }, { label: '物资出库', value: 'stock_out' },
  { label: '物资查看', value: 'stock_view' },
]

async function load() {
  loading.value = true
  try {
    const [u, o, c, r] = await Promise.all([
      systemApi.users(), genericApi.list('organizations').catch(() => []),
      genericApi.list('asset-categories').catch(() => []), systemApi.roles().catch(() => []),
    ])
    users.value = u || []; orgs.value = o || []; categories.value = c || []; roles.value = r || []
  } catch { users.value = [] } finally { loading.value = false }
}
function orgName(id) { return orgs.value.find(x => String(x.id) === String(id))?.name || '-' }

function openCreate() {
  editing.value = false
  form.value = { role: 'user', status: 'active', perms: [], cats: [], morgs: [] }
  dialogVisible.value = true
}
function openEdit(row) {
  editing.value = true
  form.value = {
    ...row,
    perms: (row.managePermissions || '').split(',').filter(Boolean),
    cats: (row.manageCategoryIds || '').split(',').filter(Boolean),
    morgs: (row.manageOrgIds || '').split(',').filter(Boolean),
  }
  dialogVisible.value = true
}
async function save() {
  if (!form.value.username) { ElMessage.warning('用户名必填'); return }
  if (!editing.value && !form.value.password) { ElMessage.warning('初始密码必填'); return }
  const payload = {
    username: form.value.username, name: form.value.name, password: form.value.password,
    orgId: form.value.orgId, role: form.value.role, status: form.value.status,
    managePermissions: form.value.perms.join(','),
    manageCategoryIds: form.value.cats.join(','),
    manageOrgIds: form.value.morgs.join(','),
    manageStockCategories: form.value.manageStockCategories || '',
  }
  try {
    if (editing.value) await systemApi.updateUser(form.value.id, payload)
    else await systemApi.createUser(payload)
    ElMessage.success('已保存'); dialogVisible.value = false; load()
  } catch (e) { ElMessage.error(e.message || '保存失败') }
}
async function remove(row) {
  await ElMessageBox.confirm(`确认删除用户 ${row.username}？`, '提示', { type: 'warning' })
  try { await systemApi.deleteUser(row.id); ElMessage.success('已删除'); load() }
  catch (e) { ElMessage.error(e.message || '删除失败') }
}
function showScope() {
  return ['device_manager', 'stock_manager'].includes(form.value.role)
}

onMounted(load)
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <div class="am-toolbar">
        <div class="am-card-title">用户列表</div><div class="spacer"></div>
        <el-button @click="router.push('/system')">← 系统管理</el-button>
        <el-button type="primary" @click="openCreate">新增用户</el-button>
      </div>
      <el-table :data="users" stripe border>
        <el-table-column prop="id" label="ID" width="80" />
        <el-table-column prop="username" label="用户名" />
        <el-table-column prop="name" label="姓名" />
        <el-table-column label="所属组织"><template #default="{ row }">{{ orgName(row.orgId) }}</template></el-table-column>
        <el-table-column prop="role" label="角色" />
        <el-table-column prop="status" label="状态" />
        <el-table-column label="操作" width="150"><template #default="{ row }"><el-button link type="primary" @click="openEdit(row)">编辑</el-button><el-button link type="danger" @click="remove(row)">删除</el-button></template></el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="dialogVisible" :title="editing ? '编辑用户' : '新增用户'" width="780px">
      <el-form :model="form" label-width="100px" :inline="true">
        <el-form-item label="用户名 *"><el-input v-model="form.username" style="width: 200px" /></el-form-item>
        <el-form-item :label="editing ? '密码(留空不变)' : '密码 *'"><el-input v-model="form.password" type="password" style="width: 200px" /></el-form-item>
        <el-form-item label="姓名"><el-input v-model="form.name" style="width: 200px" /></el-form-item>
        <el-form-item label="所属组织"><el-select v-model="form.orgId" clearable style="width: 200px"><el-option v-for="o in orgs" :key="o.id" :label="o.name" :value="o.id" /></el-select></el-form-item>
        <el-form-item label="角色"><el-select v-model="form.role" style="width: 200px"><el-option label="普通用户" value="user" /><el-option label="物资管理员" value="stock_manager" /><el-option label="设备管理员" value="device_manager" /><el-option label="系统管理员" value="admin" /></el-select></el-form-item>
        <el-form-item label="状态"><el-select v-model="form.status" style="width: 200px"><el-option label="正常" value="active" /><el-option label="禁用" value="inactive" /></el-select></el-form-item>
      </el-form>
      <div class="am-card-title">可操作权限（manage_permissions）</div>
      <el-checkbox-group v-model="form.perms" class="perm-grid"><el-checkbox v-for="p in PERMISSIONS" :key="p.value" :value="p.value">{{ p.label }}</el-checkbox></el-checkbox-group>
      <template v-if="showScope()">
        <div class="am-card-title" style="margin-top: 12px">可管理的设备分类</div>
        <el-checkbox-group v-model="form.cats" class="perm-grid"><el-checkbox v-for="c in categories" :key="c.id" :value="String(c.id)">{{ c.name }}</el-checkbox></el-checkbox-group>
        <div class="am-card-title" style="margin-top: 12px">可管理的组织</div>
        <el-checkbox-group v-model="form.morgs" class="perm-grid"><el-checkbox v-for="o in orgs" :key="o.id" :value="String(o.id)">{{ o.name }}</el-checkbox></el-checkbox-group>
      </template>
      <template #footer><el-button @click="dialogVisible = false">返回</el-button><el-button type="primary" @click="save">保存</el-button></template>
    </el-dialog>
  </div>
</template>

<style scoped>
.perm-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 6px; }
</style>
