<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { organizationApi, personApi, yzjApi } from '../api'
import OrgTreeNode from '../components/OrgTreeNode.vue'

const router = useRouter()
const tree = ref([])
const flatOrgs = ref([])
const expandedOrgIds = ref(new Set())
const personCounts = ref({})
const peopleByOrg = ref({})
const keyword = ref('')
const loading = ref(false)
const syncing = ref(false)
const syncResult = ref(null)
const syncDialogVisible = ref(false)

const selectedOrg = ref(null)
const orgForm = ref({})
const orgFormVisible = ref(false)
const orgEditing = ref(false)

const selectedPerson = ref(null)
const personForm = ref({})
const personLoading = ref(false)

const groupOrgs = computed(() => flatOrgs.value.filter(o => o.level === 1 || !o.parentId))
const deptOrgs = computed(() => flatOrgs.value.filter(o => o.parentId != null))

async function load() {
  loading.value = true
  try {
    const [t, counts] = await Promise.all([organizationApi.tree(), personApi.countsByOrg()])
    tree.value = t || []
    personCounts.value = counts || {}
    flatOrgs.value = flatten(tree.value)
    await loadAllPeople()
  } catch { tree.value = []; flatOrgs.value = []; personCounts.value = {} } finally { loading.value = false }
}
async function loadAllPeople() {
  const map = {}
  for (const o of flatOrgs.value) map[o.id] = []
  try {
    const all = await personApi.list()
    for (const p of all || []) if (p.orgId && map[p.orgId]) map[p.orgId].push(p)
  } catch { /* 已在请求层提示 */ }
  peopleByOrg.value = map
}
async function loadPeopleByKeyword() {
  if (!keyword.value) { loadAllPeople(); collapseAll(); return }
  loading.value = true
  try {
    const all = await personApi.search(keyword.value)
    const map = {}
    for (const p of all || []) { (map[p.orgId] ||= []).push(p) }
    peopleByOrg.value = map
    expandAll()
  } catch { peopleByOrg.value = {} } finally { loading.value = false }
}
function flatten(nodes, out = []) {
  for (const n of nodes || []) { out.push(n); flatten(n.children, out) }
  return out
}
function toggleOrg(id) {
  const next = new Set(expandedOrgIds.value)
  if (next.has(id)) next.delete(id)
  else next.add(id)
  expandedOrgIds.value = next
}
function expandAll() { expandedOrgIds.value = new Set(flatOrgs.value.map(o => o.id)) }
function collapseAll() { expandedOrgIds.value = new Set() }

function viewOrg(node) {
  selectedOrg.value = node
  orgEditing.value = true
  orgForm.value = {
    id: node.id, name: node.name, code: node.code, parentId: node.parentId || null,
    orgType: node.orgType, status: node.status,
  }
}
function newOrg(parent) {
  orgEditing.value = false
  orgForm.value = { parentId: parent?.id || null, name: '', code: '', orgType: parent ? 'DEPT' : 'GROUP', status: 'active' }
  orgFormVisible.value = true
}
function editOrg(node) { viewOrg(node); orgFormVisible.value = true }

async function saveOrg() {
  if (!orgForm.value.name) { ElMessage.warning('组织名称必填'); return }
  try {
    if (orgEditing.value) await organizationApi.update(orgForm.value.id, orgForm.value)
    else await organizationApi.create(orgForm.value)
    ElMessage.success('已保存'); orgFormVisible.value = false; load()
  } catch (e) { ElMessage.error(e.message || '保存失败') }
}
async function removeOrg(node) {
  try { await ElMessageBox.confirm(`确认删除组织「${node.name}」？有下级、人员或资产的组织不可删除。`, '提示', { type: 'warning' }) }
  catch { return }
  try { await organizationApi.remove(node.id); ElMessage.success('已删除'); load() }
  catch (e) { ElMessage.error(e.message || '删除失败') }
}

async function selectPerson(p) {
  selectedPerson.value = p
  const org = flatOrgs.value.find(o => o.id === p.orgId)
  personForm.value = { ...p, groupId: p.groupId || org?.parentId || null }
}
async function addPerson(org) {
  selectedPerson.value = null
  const target = org || selectedOrg.value
  const groupId = target ? (target.parentId || (target.level === 1 ? target.id : null)) : null
  personForm.value = {
    name: '', jobNumber: '', orgId: target?.id || null, groupId: groupId || null,
    dept: target?.name || '', position: '', phone: '', email: '', status: 'active',
  }
}
async function savePerson() {
  if (!personForm.value.name) { ElMessage.warning('姓名必填'); return }
  try {
    const payload = { ...personForm.value }
    if (payload.id) await personApi.update(payload.id, payload)
    else await personApi.create(payload)
    ElMessage.success('已保存'); load()
    selectedPerson.value = null
  } catch (e) { ElMessage.error(e.message || '保存失败') }
}
async function removePerson() {
  if (!personForm.value.id) return
  try { await ElMessageBox.confirm(`确认删除人员「${personForm.value.name}」？`, '提示', { type: 'warning' }) }
  catch { return }
  try { await personApi.remove(personForm.value.id); ElMessage.success('已删除'); load(); selectedPerson.value = null }
  catch (e) { ElMessage.error(e.message || '删除失败') }
}

function onGroupChange() {
  personForm.value.orgId = null
}
const filteredDeptOrgs = computed(() => {
  const gid = personForm.value.groupId
  if (!gid) return deptOrgs.value
  return deptOrgs.value.filter(o => o.parentId === gid)
})
async function exportPersons() {
  try {
    const blob = await personApi.exportCsv()
    const url = URL.createObjectURL(blob)
    const a = document.createElement('a'); a.href = url; a.download = '人员信息.csv'
    a.click(); URL.revokeObjectURL(url)
  } catch (e) { ElMessage.error(e.message || '导出失败') }
}
function importPersons() { document.getElementById('personCsvInput').click() }
async function onImportFile(e) {
  const file = e.target.files[0]
  if (!file) return
  try {
    const r = await personApi.importCsv(file)
    ElMessage.success(`导入完成：成功 ${r.imported}，跳过 ${r.skipped}`)
    load()
  } catch (err) { ElMessage.error(err.message || '导入失败') }
  e.target.value = ''
}

async function syncContacts() {
  try {
    await ElMessageBox.confirm('从云之家拉取组织与人员，按 openId/工号增量匹配；不会删除现有数据，离职人员将置为停用。确认同步？', '同步云之家', { type: 'warning' })
  } catch { return }
  syncing.value = true
  try {
    const r = await yzjApi.syncContacts()
    syncResult.value = r
    syncDialogVisible.value = true
    load()
  } catch (e) { ElMessage.error(e.message || '同步失败') }
  finally { syncing.value = false }
}

function orgLabel(id) { return flatOrgs.value.find(o => o.id === id)?.name || '' }

onMounted(load)
</script>

<template>
  <div class="am-page">
    <input id="personCsvInput" type="file" accept=".csv" style="display:none" @change="onImportFile" />
    <div class="am-card-title" style="margin-bottom:12px">🏗️ 组织架构与人员管理</div>
    <el-row :gutter="12">
      <!-- 左侧：组织树 + 人员 -->
      <el-col :span="10">
        <div class="am-card" style="height: 72vh; overflow: auto">
          <div class="am-toolbar">
            <el-input v-model="keyword" placeholder="输入姓名搜索" style="width: 180px" @keyup.enter="loadPeopleByKeyword" />
            <el-button @click="loadPeopleByKeyword">搜索</el-button>
            <el-button size="small" type="warning" :loading="syncing" @click="syncContacts">同步云之家</el-button>
            <el-button link @click="router.push('/system')">系统管理</el-button>
          </div>
          <div class="am-toolbar">
            <span style="font-weight:700">组织架构</span>
            <el-button link size="small" @click="expandAll">全部展开</el-button>
            <el-button link size="small" @click="collapseAll">全部折叠</el-button>
            <div class="spacer"></div>
            <el-button size="small" @click="exportPersons">导出</el-button>
            <el-button size="small" @click="importPersons">导入</el-button>
            <el-button size="small" type="success" @click="newOrg(null)">新增组织</el-button>
            <el-button size="small" type="primary" @click="addPerson(null)">添加人员</el-button>
          </div>
          <div v-if="loading" class="am-card"><el-skeleton :rows="8" animated /></div>
          <div v-else>
            <OrgTreeNode
              v-for="node in tree"
              :key="node.id"
              :node="node"
              :expanded-ids="expandedOrgIds"
              :selected-org-id="selectedOrg?.id"
              :person-counts="personCounts"
              :people-by-org="peopleByOrg"
              :depth="0"
              @view="viewOrg"
              @new-org="newOrg"
              @add-person="addPerson"
              @select-person="selectPerson"
              @toggle="toggleOrg"
            />
          </div>
        </div>
      </el-col>

      <!-- 右侧：维护表单 -->
      <el-col :span="14">
        <div class="am-card">
          <template v-if="selectedPerson || personForm.id">
            <div class="am-card-title" style="background:#0db9d2;color:#fff;padding:8px 12px">👤 人员信息维护</div>
            <el-form :model="personForm" label-width="110px" style="margin-top:16px">
              <el-row :gutter="12">
                <el-col :span="12">
                  <el-form-item label="所属组织">
                    <el-select v-model="personForm.groupId" clearable @change="onGroupChange" style="width:100%">
                      <el-option v-for="o in groupOrgs" :key="o.id" :label="o.name" :value="o.id" />
                    </el-select>
                  </el-form-item>
                </el-col>
                <el-col :span="12">
                  <el-form-item label="部门">
                    <el-select v-model="personForm.orgId" style="width:100%">
                      <el-option v-for="o in filteredDeptOrgs" :key="o.id" :label="o.name" :value="o.id" />
                    </el-select>
                  </el-form-item>
                </el-col>
              </el-row>
              <el-row :gutter="12">
                <el-col :span="12"><el-form-item label="姓名 *"><el-input v-model="personForm.name" /></el-form-item></el-col>
                <el-col :span="12"><el-form-item label="工号"><el-input v-model="personForm.jobNumber" /></el-form-item></el-col>
              </el-row>
              <el-row :gutter="12">
                <el-col :span="12"><el-form-item label="职位"><el-input v-model="personForm.position" /></el-form-item></el-col>
                <el-col :span="12"><el-form-item label="电话"><el-input v-model="personForm.phone" /></el-form-item></el-col>
              </el-row>
              <el-row :gutter="12">
                <el-col :span="12"><el-form-item label="邮箱"><el-input v-model="personForm.email" /></el-form-item></el-col>
                <el-col :span="12">
                  <el-form-item label="状态">
                    <el-select v-model="personForm.status" style="width:100%">
                      <el-option label="在职" value="在职" /><el-option label="离职" value="离职" />
                      <el-option label="active" value="active" /><el-option label="inactive" value="inactive" />
                    </el-select>
                  </el-form-item>
                </el-col>
              </el-row>
              <el-form-item>
                <el-button type="primary" style="width:100%;background:#0db9d2;border-color:#0db9d2" @click="savePerson">💾 保存人员</el-button>
              </el-form-item>
              <el-form-item v-if="personForm.id">
                <el-button type="danger" style="width:100%" @click="removePerson">🗑 删除</el-button>
              </el-form-item>
            </el-form>
          </template>
          <template v-else-if="selectedOrg">
            <div class="am-card-title" style="background:#409eff;color:#fff;padding:8px 12px">🏢 组织信息维护</div>
            <el-form :model="orgForm" label-width="110px" style="margin-top:16px">
              <el-form-item label="组织名称"><el-input v-model="orgForm.name" /></el-form-item>
              <el-form-item label="组织编码"><el-input v-model="orgForm.code" /></el-form-item>
              <el-form-item label="上级组织">
                <el-select v-model="orgForm.parentId" clearable style="width:100%">
                  <el-option v-for="o in flatOrgs" :key="o.id" :label="o.name" :value="o.id" />
                </el-select>
              </el-form-item>
              <el-form-item label="类型">
                <el-select v-model="orgForm.orgType" style="width:100%">
                  <el-option label="集团" value="GROUP" /><el-option label="公司" value="COMPANY" /><el-option label="部门" value="DEPT" />
                </el-select>
              </el-form-item>
              <el-form-item label="状态">
                <el-select v-model="orgForm.status" style="width:100%">
                  <el-option label="启用" value="active" /><el-option label="停用" value="disabled" />
                </el-select>
              </el-form-item>
              <el-form-item>
                <el-button type="primary" style="width:100%" @click="saveOrg">💾 保存组织</el-button>
              </el-form-item>
              <el-form-item>
                <el-button type="danger" style="width:100%" @click="removeOrg(selectedOrg)">🗑 删除组织</el-button>
              </el-form-item>
            </el-form>
          </template>
          <div v-else class="am-empty">请从左侧选择组织或人员</div>
        </div>
      </el-col>
    </el-row>

    <el-dialog v-model="orgFormVisible" :title="orgEditing ? '编辑组织' : '新增组织'" width="520px">
      <el-form :model="orgForm" label-width="100px">
        <el-form-item label="组织名称 *"><el-input v-model="orgForm.name" /></el-form-item>
        <el-form-item label="组织编码"><el-input v-model="orgForm.code" /></el-form-item>
        <el-form-item label="上级组织"><el-select v-model="orgForm.parentId" clearable style="width:100%"><el-option v-for="o in flatOrgs" :key="o.id" :label="o.name" :value="o.id" /></el-select></el-form-item>
        <el-form-item label="类型"><el-select v-model="orgForm.orgType" style="width:100%"><el-option label="集团" value="GROUP" /><el-option label="公司" value="COMPANY" /><el-option label="部门" value="DEPT" /></el-select></el-form-item>
      </el-form>
      <template #footer><el-button @click="orgFormVisible=false">取消</el-button><el-button type="primary" @click="saveOrg">保存</el-button></template>
    </el-dialog>

    <el-dialog v-model="syncDialogVisible" title="云之家同步结果" width="540px">
      <el-descriptions v-if="syncResult" :column="2" border size="small">
        <el-descriptions-item label="组织拉取">{{ syncResult.deptsFetched }}</el-descriptions-item>
        <el-descriptions-item label="组织新增">{{ syncResult.deptsCreated }}</el-descriptions-item>
        <el-descriptions-item label="组织更新">{{ syncResult.deptsUpdated }}</el-descriptions-item>
        <el-descriptions-item label="组织失败">{{ syncResult.deptErrors }}</el-descriptions-item>
        <el-descriptions-item label="人员拉取">{{ syncResult.personsFetched }}</el-descriptions-item>
        <el-descriptions-item label="人员新增">{{ syncResult.personsCreated }}</el-descriptions-item>
        <el-descriptions-item label="人员更新">{{ syncResult.personsUpdated }}</el-descriptions-item>
        <el-descriptions-item label="离职停用">{{ syncResult.personsDeactivated }}</el-descriptions-item>
        <el-descriptions-item label="人员失败">{{ syncResult.personErrors }}</el-descriptions-item>
        <el-descriptions-item label="耗时">{{ (syncResult.elapsedMs / 1000).toFixed(1) }} 秒</el-descriptions-item>
      </el-descriptions>
      <template #footer><el-button type="primary" @click="syncDialogVisible=false">知道了</el-button></template>
    </el-dialog>
  </div>
</template>
