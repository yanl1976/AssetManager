<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { genericApi, publicApi, personApi } from '../api'

const router = useRouter()
const tree = ref([])
const categories = ref([])
const formVisible = ref(false)
const editing = ref(false)
const form = ref({})
const managerVisible = ref(false)
const managerCat = ref(null)
const managerKeyword = ref('')
const managers = ref([])

async function load() {
  try {
    const list = await genericApi.list('asset-categories')
    categories.value = list || []
    tree.value = buildTree(categories.value)
  } catch { categories.value = []; tree.value = [] }
}
function buildTree(list, parentId = null) {
  return list.filter(c => String(c.parentId || '') === String(parentId || ''))
    .map(c => ({ ...c, children: buildTree(list, c.id) }))
}
function openCreate(parent) {
  editing.value = false
  form.value = { parentId: parent?.id || null, isStock: 0, status: '启用', depreciationYears: 5 }
  formVisible.value = true
}
function openEdit(row) { editing.value = true; form.value = { ...row }; formVisible.value = true }
async function save() {
  if (!form.value.name) { ElMessage.warning('分类名称必填'); return }
  try {
    if (editing.value) await genericApi.update('asset-categories', form.value.id, form.value)
    else await genericApi.create('asset-categories', form.value)
    ElMessage.success('已保存'); formVisible.value = false; load()
  } catch (e) { ElMessage.error(e.message || '保存失败') }
}
async function remove(row) {
  await ElMessageBox.confirm(`确认删除分类 ${row.name}？`, '提示', { type: 'warning' })
  try { await genericApi.remove('asset-categories', row.id); ElMessage.success('已删除'); load() }
  catch (e) { ElMessage.error(e.message || '删除失败') }
}
function openManagers(row) { managerCat.value = row; managerKeyword.value = ''; managers.value = []; managerVisible.value = true; searchManagers() }
async function searchManagers() {
  try { managers.value = await personApi.search(managerKeyword.value) || [] } catch { managers.value = [] }
}
function assetTypeLabel(t) { return { 'tool': '工具类', 'device': '设备类', 'fixed': '固定资产', 'consumable': '消耗品' }[t] || t || '-' }

function flatten(nodes, level = 1) {
  const out = []
  for (const n of nodes || []) {
    const { children, ...row } = n
    out.push({ ...row, _level: level })
    out.push(...flatten(children, level + 1))
  }
  return out
}

onMounted(load)
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <div class="am-toolbar">
        <div class="am-card-title">🏷️ 资产分类管理</div><div class="spacer"></div>
        <el-button @click="router.push('/system')">⬅️ 返回</el-button>
        <el-button type="primary" @click="openCreate(null)">新增根分类</el-button>
      </div>
      <el-table :data="flatten(tree)" stripe border>
        <el-table-column label="分类名称" min-width="220"><template #default="{ row }"><span :style="{ paddingLeft: (row._level - 1) * 18 + 'px' }">{{ row._level > 1 ? '└ ' : '' }}{{ row.name }}</span></template></el-table-column>
        <el-table-column prop="code" label="分类编码" />
        <el-table-column label="资产类型"><template #default="{ row }">{{ assetTypeLabel(row.assetType) }}</template></el-table-column>
        <el-table-column prop="depreciationYears" label="折旧年限" width="100" />
        <el-table-column label="工具类物资"><template #default="{ row }">{{ row.isStock === 1 ? '是' : '否' }}</template></el-table-column>
        <el-table-column prop="status" label="状态" width="90" />
        <el-table-column label="管理人" width="100"><template #default="{ row }"><el-button link type="primary" @click="openManagers(row)">查看</el-button></template></el-table-column>
        <el-table-column label="操作" width="250" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openCreate(row)">新增子类</el-button>
            <el-button link type="warning" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="formVisible" :title="editing ? '编辑分类' : '新增分类'" width="560px">
      <el-form :model="form" label-width="100px">
        <el-form-item label="分类名称 *"><el-input v-model="form.name" /></el-form-item>
        <el-form-item label="分类编码"><el-input v-model="form.code" /></el-form-item>
        <el-form-item label="上级分类"><el-select v-model="form.parentId" clearable style="width: 100%"><el-option v-for="c in categories" :key="c.id" :label="c.name" :value="c.id" /></el-select></el-form-item>
        <el-form-item label="资产类型">
          <el-select v-model="form.assetType" style="width: 100%"><el-option label="工具类" value="tool" /><el-option label="设备类" value="device" /><el-option label="固定资产" value="fixed" /><el-option label="消耗品" value="consumable" /></el-select>
        </el-form-item>
        <el-form-item label="折旧年限"><el-input-number v-model="form.depreciationYears" :min="0" /></el-form-item>
        <el-form-item label="工具类物资"><el-switch v-model="form.isStock" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item label="状态"><el-select v-model="form.status" style="width: 100%"><el-option label="启用" value="启用" /><el-option label="停用" value="停用" /></el-select></el-form-item>
      </el-form>
      <template #footer><el-button @click="formVisible = false">取消</el-button><el-button type="primary" @click="save">保存</el-button></template>
    </el-dialog>

    <el-dialog v-model="managerVisible" :title="`${managerCat?.name || ''} - 管理人`" width="560px">
      <el-input v-model="managerKeyword" placeholder="搜索姓名/工号" style="width: 240px" @keyup.enter="searchManagers" />
      <el-button @click="searchManagers">搜索</el-button>
      <el-table :data="managers" stripe border size="small" style="margin-top: 10px">
        <el-table-column prop="name" label="姓名" /><el-table-column prop="jobNumber" label="工号" />
        <el-table-column prop="dept" label="部门" />
      </el-table>
      <template #footer><el-button @click="managerVisible = false">关闭</el-button></template>
    </el-dialog>
  </div>
</template>
