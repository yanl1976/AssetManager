<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { genericApi, organizationApi } from '../api'

const route = useRoute()
const resources = {
  organizations: { path: 'organizations', title: '组织管理', columns: [['name', '名称'], ['code', '编码'], ['level', '层级'], ['orgType', '类型'], ['status', '状态']], fields: [['name', '名称', 'text'], ['code', '编码', 'text'], ['parentId', '上级ID', 'number'], ['level', '层级', 'number'], ['orgType', '类型', 'text'], ['status', '状态', 'text']] },
  categories: { path: 'asset-categories', title: '资产分类', columns: [['name', '名称'], ['code', '编码'], ['depreciationYears', '折旧年限'], ['assetType', '资产类型'], ['status', '状态']], fields: [['name', '名称', 'text'], ['code', '编码', 'text'], ['parentId', '上级ID', 'number'], ['depreciationYears', '折旧年限', 'number'], ['assetType', '资产类型', 'text'], ['isStock', '库存标记', 'number'], ['status', '状态', 'text']] },
  persons: { path: 'persons', title: '人员管理', columns: [['name', '姓名'], ['jobNumber', '工号'], ['dept', '部门'], ['position', '岗位'], ['phone', '电话']], fields: [['name', '姓名', 'text'], ['jobNumber', '工号', 'text'], ['orgId', '组织ID', 'number'], ['dept', '部门', 'text'], ['position', '岗位', 'text'], ['phone', '电话', 'text'], ['email', '邮箱', 'text'], ['status', '状态', 'text']] },
  suppliers: { path: 'suppliers', title: '供应商', columns: [['name', '名称'], ['contact', '联系人'], ['phone', '电话'], ['address', '地址']], fields: [['name', '名称', 'text'], ['contact', '联系人', 'text'], ['phone', '电话', 'text'], ['address', '地址', 'text'], ['status', '状态', 'text']] },
  statuses: { path: 'asset-statuses', title: '状态定义', columns: [['name', '名称'], ['code', '编码'], ['sortOrder', '排序'], ['color', '颜色']], fields: [['name', '名称', 'text'], ['code', '编码', 'text'], ['description', '说明', 'text'], ['sortOrder', '排序', 'number'], ['status', '状态', 'text'], ['color', '颜色', 'text'], ['colorBg', '背景色', 'text'], ['colorText', '文字色', 'text']] },
  'code-rules': { path: 'code-rules', title: '编码规则', columns: [['categoryName', '分类名称'], ['prefixCode', '前缀'], ['description', '说明'], ['sortOrder', '排序']], fields: [['categoryId', '分类ID', 'number'], ['categoryName', '分类名称', 'text'], ['prefixCode', '前缀', 'text'], ['description', '说明', 'text'], ['sortOrder', '排序', 'number'], ['status', '状态', 'text']] },
  'stock-categories': { path: 'stock-categories', title: '库存分类', columns: [['name', '名称'], ['code', '编码'], ['managerIds', '管理人ID']], fields: [['name', '名称', 'text'], ['code', '编码', 'text'], ['parentId', '上级ID', 'number'], ['orgId', '组织ID', 'number'], ['managerIds', '管理人ID', 'text']] },
  depreciation: { path: 'depreciation-records', title: '折旧记录', columns: [['assetId', '资产ID'], ['depreciationYear', '年'], ['depreciationMonth', '月'], ['depreciation', '本月折旧'], ['netValue', '净值']], fields: [['assetId', '资产ID', 'number'], ['depreciationYear', '年', 'number'], ['depreciationMonth', '月', 'number'], ['originalValue', '原值', 'number'], ['depreciation', '本月折旧', 'number'], ['accumulated', '累计折旧', 'number'], ['netValue', '净值', 'number']] },
}
const config = computed(() => resources[route.params.resource || route.meta.resource] || resources.organizations)
const isOrg = computed(() => config.value.path === 'organizations')
const rows = ref([])
const orgTree = ref([])
const loading = ref(false)
const dialogVisible = ref(false)
const editing = ref(false)
const form = ref({})

async function load() {
  loading.value = true
  try {
    rows.value = await genericApi.list(config.value.path) || []
    if (isOrg.value) orgTree.value = await organizationApi.tree()
  } catch { rows.value = [] } finally { loading.value = false }
}

function openCreate() { editing.value = false; form.value = {}; dialogVisible.value = true }
function openEdit(row) { editing.value = true; form.value = { ...row }; dialogVisible.value = true }

async function save() {
  try {
    const payload = { ...form.value }
    if (isOrg.value) delete payload.level
    if (editing.value) await genericApi.update(config.value.path, payload.id, payload)
    else await genericApi.create(config.value.path, payload)
    ElMessage.success('保存成功')
    dialogVisible.value = false
    load()
  } catch (error) { ElMessage.error(error.message || '保存失败') }
}

async function remove(row) {
  await ElMessageBox.confirm('确认删除该记录？', '提示', { type: 'warning' })
  await genericApi.remove(config.value.path, row.id)
  ElMessage.success('已删除')
  load()
}

watch(() => [route.params.resource, route.meta.resource], load)
onMounted(load)
</script>

<template>
  <div class="am-page">
    <div v-if="isOrg" class="am-card">
      <div class="am-card-title">组织树（当前权限范围）</div>
      <el-tree :data="orgTree" :props="{ children: 'children', label: 'name' }" default-expand-all />
    </div>
    <div class="am-card">
      <div class="am-toolbar"><span style="font-weight: 700">{{ config.title }}</span><div class="spacer"></div><el-button v-perm="'basic_edit'" type="primary" @click="openCreate">新增</el-button><el-button @click="load">刷新</el-button></div>
      <div v-if="loading" class="am-card"><el-skeleton :rows="5" animated /></div>
      <div v-else-if="!rows.length" class="am-empty">暂无数据</div>
      <div v-else class="am-table-wrap">
        <el-table :data="rows" stripe border>
          <el-table-column v-for="[prop, label] in config.columns" :key="prop" :prop="prop" :label="label" min-width="130" />
          <el-table-column label="操作" width="130" fixed="right"><template #default="{ row }"><el-button v-perm="'basic_edit'" link type="primary" @click="openEdit(row)">编辑</el-button><el-button v-perm="'basic_edit'" link type="danger" @click="remove(row)">删除</el-button></template></el-table-column>
        </el-table>
      </div>
    </div>
    <el-dialog v-model="dialogVisible" :title="(editing ? '编辑' : '新增') + config.title" width="620px">
      <el-form :model="form" label-width="110px">
        <el-form-item v-for="[prop, label, type] in config.fields" :key="prop" :label="label">
          <template v-if="isOrg && prop === 'parentId'">
            <el-select v-model="form[prop]" clearable filterable placeholder="顶级组织" style="width: 100%">
              <el-option v-for="org in rows" :key="org.id" :label="org.name" :value="org.id" :disabled="org.id === form.id" />
            </el-select>
          </template>
          <el-input v-else-if="isOrg && prop === 'level'" :model-value="form[prop] || 1" disabled />
          <el-input v-else-if="type === 'text'" v-model="form[prop]" />
          <el-input-number v-else-if="type === 'number'" v-model="form[prop]" :min="0" />
          <el-date-picker v-else-if="type === 'date'" v-model="form[prop]" type="date" value-format="YYYY-MM-DD" />
          <el-input v-else v-model="form[prop]" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer><el-button @click="dialogVisible = false">取消</el-button><el-button type="primary" @click="save">保存</el-button></template>
    </el-dialog>
  </div>
</template>
