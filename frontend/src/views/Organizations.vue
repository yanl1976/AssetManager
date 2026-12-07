<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { genericApi, organizationApi, personApi } from '../api'

const router = useRouter()
const tree = ref([])
const orgs = ref([])
const personCounts = ref({})
const loading = ref(false)
const formVisible = ref(false)
const editing = ref(false)
const form = ref({})
const personVisible = ref(false)
const personOrg = ref(null)
const personKeyword = ref('')
const persons = ref([])
const personLoading = ref(false)

async function load() {
  loading.value = true
  try {
    const [t, o, counts] = await Promise.all([
      organizationApi.tree(), genericApi.list('organizations'), personApi.countsByOrg(),
    ])
    tree.value = t || []
    orgs.value = o || []
    personCounts.value = counts || {}
  } catch { tree.value = []; orgs.value = []; personCounts.value = {} } finally { loading.value = false }
}
function openCreate(parent) {
  editing.value = false
  form.value = { parentId: parent?.id || null, name: '', code: '', orgType: 'DEPT', status: 'active' }
  formVisible.value = true
}
function openEdit(node) {
  editing.value = true
  form.value = {
    id: node.id, name: node.name, code: node.code, parentId: node.parentId || null,
    orgType: node.orgType, status: node.status,
  }
  formVisible.value = true
}
async function save() {
  if (!form.value.name) { ElMessage.warning('组织名称必填'); return }
  try {
    if (editing.value) await organizationApi.update(form.value.id, form.value)
    else await organizationApi.create(form.value)
    ElMessage.success('已保存'); formVisible.value = false; load()
  } catch (e) { ElMessage.error(e.message || '保存失败') }
}
async function remove(node) {
  try {
    await ElMessageBox.confirm(`确认删除组织 ${node.name}？有下级、人员或资产的组织不可删除。`, '提示', { type: 'warning' })
  } catch { return }
  try { await organizationApi.remove(node.id); ElMessage.success('已删除'); load() }
  catch (e) { ElMessage.error(e.message || '删除失败') }
}
async function openPersons(node) {
  personOrg.value = node
  personKeyword.value = ''
  personVisible.value = true
  await searchPerson()
}
async function searchPerson() {
  if (!personOrg.value) return
  personLoading.value = true
  try {
    persons.value = await personApi.byOrg(personOrg.value.id, personKeyword.value || undefined)
  } catch { persons.value = [] } finally { personLoading.value = false }
}

onMounted(load)
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <div class="am-toolbar">
        <div class="am-card-title">🏗️ 组织架构</div><div class="spacer"></div>
        <el-button @click="router.push('/system')">⬅️ 返回</el-button>
        <el-button type="primary" @click="openCreate(null)">新增根组织</el-button>
      </div>
      <div v-if="loading" class="am-card"><el-skeleton :rows="5" animated /></div>
      <el-table v-else :data="tree" stripe border row-key="id" :tree-props="{ children: 'children' }" default-expand-all>
        <el-table-column prop="name" label="组织名称" min-width="240" />
        <el-table-column prop="code" label="组织编码" min-width="140" />
        <el-table-column prop="orgType" label="类型" width="100" />
        <el-table-column prop="level" label="层级" width="80" />
        <el-table-column label="人数" width="90">
          <template #default="{ row }"><el-button link type="primary" @click="openPersons(row)">{{ personCounts[row.id] || 0 }}</el-button></template>
        </el-table-column>
        <el-table-column label="操作" width="250" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openCreate(row)">新增下级</el-button>
            <el-button link type="warning" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="formVisible" :title="editing ? '编辑组织' : '新增组织'" width="520px">
      <el-form :model="form" label-width="100px">
        <el-form-item label="组织名称 *"><el-input v-model="form.name" /></el-form-item>
        <el-form-item label="组织编码"><el-input v-model="form.code" /></el-form-item>
        <el-form-item label="上级组织"><el-select v-model="form.parentId" clearable style="width: 100%" :disabled="editing"><el-option v-for="o in orgs" :key="o.id" :label="o.name" :value="o.id" /></el-select></el-form-item>
        <el-form-item label="类型"><el-select v-model="form.orgType" style="width: 100%"><el-option label="集团" value="GROUP" /><el-option label="公司" value="COMPANY" /><el-option label="部门" value="DEPT" /></el-select></el-form-item>
        <el-form-item label="状态"><el-select v-model="form.status" style="width: 100%"><el-option label="启用" value="active" /><el-option label="停用" value="disabled" /></el-select></el-form-item>
      </el-form>
      <template #footer><el-button @click="formVisible = false">取消</el-button><el-button type="primary" @click="save">保存</el-button></template>
    </el-dialog>

    <el-dialog v-model="personVisible" :title="`${personOrg?.name || ''} - 人员`" width="640px">
      <div class="am-toolbar"><el-input v-model="personKeyword" placeholder="搜索姓名/工号" style="width: 240px" @keyup.enter="searchPerson" /><el-button @click="searchPerson">搜索</el-button></div>
      <div v-if="personLoading" class="am-card"><el-skeleton :rows="3" animated /></div>
      <el-table v-else :data="persons" stripe border size="small">
        <el-table-column prop="name" label="姓名" /><el-table-column prop="jobNumber" label="工号" />
        <el-table-column prop="orgName" label="组织" /><el-table-column prop="dept" label="部门" />
        <el-table-column prop="position" label="职位" />
      </el-table>
      <template #footer><el-button @click="personVisible = false">关闭</el-button></template>
    </el-dialog>
  </div>
</template>
