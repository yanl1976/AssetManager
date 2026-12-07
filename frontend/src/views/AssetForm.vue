<script setup>
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { assetApi, genericApi, publicApi, personApi } from '../api'
import { useUserStore } from '../store/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const editing = computed(() => route.meta.mode === 'edit')
const orgs = ref([])
const categories = ref([])
const subCategories = ref([])
const statuses = ref([])
const suppliers = ref([])
const form = ref({ status: '在库', isTool: 0, depreciationMonths: 60, toolUsageCount: 0, toolMaintenanceCycle: 30, wearLevel: '' })
const personKeyword = ref('')
const persons = ref([])
const supplierVisible = ref(false)
const supplierForm = ref({})
const keepers = computed(() => {
  const set = new Set()
  if (form.value.keeper) set.add(form.value.keeper)
  persons.value.forEach(p => { if (p.name) set.add(p.name) })
  return [...set]
})

async function loadOptions() {
  const [o, c, s, sup] = await Promise.all([
    genericApi.list('organizations'), genericApi.list('asset-categories'),
    genericApi.list('asset-statuses'), genericApi.list('suppliers'),
  ])
  orgs.value = o || []; categories.value = c || []; statuses.value = s || []; suppliers.value = sup || []
}

async function searchPerson() {
  try { persons.value = await personApi.search(personKeyword.value) || [] } catch { persons.value = [] }
}
function selectPerson(p) {
  form.value.keeper = p.name
  form.value.keeperPersonId = p.id || null
  const dept = p.dept || p.orgName || ''
  if (dept) form.value.dept = dept
}
function onKeeperChange(name) {
  const p = persons.value.find(x => x.name === name)
  const dept = p?.dept || p?.orgName || ''
  if (dept) form.value.dept = dept
}
function openPersonPopup() {
  const w = 800, h = 600
  window.open('/persons/select', 'personSelect', `width=${w},height=${h},scrollbars=yes,left=${(screen.width - w) / 2},top=${(screen.height - h) / 2}`)
}
function onPersonMessage(event) {
  if (event.data?.type === 'person_selected' && event.data.name) {
    form.value.keeper = event.data.name
    form.value.keeperPersonId = event.data.personId || null
    if (event.data.dept) form.value.dept = event.data.dept
    if (!persons.value.some(p => p.name === event.data.name)) persons.value.push({ name: event.data.name, dept: event.data.dept })
  }
}
window.addEventListener('message', onPersonMessage)
onUnmounted(() => window.removeEventListener('message', onPersonMessage))

async function previewNo() {
  if (!form.value.categoryId) { ElMessage.warning('请先选择分类'); return }
  try {
    const data = await assetApi.nextNo(form.value.categoryId)
    form.value.assetNo = typeof data === 'string' ? data : (data.assetNo || data.nextNo || '')
  } catch (e) { ElMessage.error(e.message || '编号生成失败') }
}
watch(() => form.value.categoryId, () => {
  subCategories.value = categories.value.filter(c => c.parentId === form.value.categoryId)
  if (!editing.value && !form.value.assetNo) previewNo()
})

async function saveSupplier() {
  if (!supplierForm.value.name) { ElMessage.warning('供应商名称必填'); return }
  try {
    const res = await genericApi.create('suppliers', supplierForm.value)
    supplierForm.value = {}; supplierVisible.value = false
    await loadOptions()
    if (res?.data?.id) form.value.supplierId = res.data.id
    ElMessage.success('供应商已保存')
  } catch (e) { ElMessage.error(e.message || '保存失败') }
}

onMounted(async () => {
  await loadOptions()
  if (!editing.value) {
    if (!form.value.registerDate) form.value.registerDate = new Date().toISOString().slice(0, 10)
    return
  }
  try { form.value = { ...await assetApi.get(route.params.id) } } catch { /* 请求层已提示 */ }
})

async function save() {
  if (!form.value.name) { ElMessage.warning('资产名称必填'); return }
  if (!form.value.orgId) { ElMessage.warning('所属组织必填'); return }
  if (!form.value.categoryId) { ElMessage.warning('设备分类必填'); return }
  try {
    if (editing.value) await assetApi.update(form.value.id, form.value)
    else await assetApi.create(form.value)
    ElMessage.success('保存成功')
    router.push('/assets')
  } catch (error) { ElMessage.error(error.message || '保存失败') }
}
</script>

<template>
  <div class="am-page">
    <div class="am-toolbar">
      <div class="am-card-title">{{ editing ? '✏️ 编辑资产' : '➕ 新增资产' }}</div>
      <div class="spacer"></div>
      <el-button type="primary" @click="save">💾 保存</el-button>
      <el-button @click="router.push('/assets')">← 返回列表</el-button>
    </div>

    <div class="am-card form-section">
      <div class="am-card-title">📋 基本信息</div>
      <el-form :model="form" label-width="130px" :inline="true">
        <el-form-item label="资产名称 *"><el-input v-model="form.name" style="width: 260px" /></el-form-item>
        <el-form-item label="资产编号">
          <el-input v-model="form.assetNo" placeholder="留空自动生成" style="width: 210px" />
          <el-button link type="primary" @click="previewNo">生成</el-button>
        </el-form-item>
        <el-form-item label="所属组织 *"><el-select v-model="form.orgId" style="width: 260px"><el-option v-for="o in orgs" :key="o.id" :label="o.name" :value="o.id" /></el-select></el-form-item>
        <el-form-item label="固定资产编号"><el-input v-model="form.fixedAssetNumber" style="width: 260px" /></el-form-item>
        <el-form-item label="状态"><el-select v-model="form.status" :disabled="editing" style="width: 260px"><el-option v-for="s in statuses" :key="s.id" :label="s.name" :value="s.name" /></el-select></el-form-item>
        <el-form-item label="登记日期"><el-date-picker v-model="form.registerDate" type="date" value-format="YYYY-MM-DD" style="width: 260px" /></el-form-item>
        <el-form-item label="设备分类 *">
          <el-select v-model="form.categoryId" style="width: 260px"><el-option v-for="c in categories.filter(x => !x.parentId || [19,32].includes(x.parentId))" :key="c.id" :label="c.name" :value="c.id" /></el-select>
        </el-form-item>
        <el-form-item label="子分类">
          <el-select v-model="form.subCategoryId" clearable placeholder="子分类" style="width: 260px"><el-option v-for="c in subCategories" :key="c.id" :label="c.name" :value="c.id" /></el-select>
        </el-form-item>
        <el-form-item label="使用人">
          <el-input v-model="personKeyword" :disabled="editing" placeholder="搜索..." style="width: 150px" @keyup.enter="searchPerson" />
          <el-button link type="primary" :disabled="editing" @click="searchPerson">搜索</el-button>
          <el-button link type="primary" :disabled="editing" @click="openPersonPopup">弹窗选择</el-button>
          <el-select v-model="form.keeper" :disabled="editing" filterable allow-create placeholder="选择或输入" style="width: 180px" @change="onKeeperChange">
            <el-option v-for="k in keepers" :key="k" :label="k" :value="k" />
          </el-select>
        </el-form-item>
        <el-form-item label="部门"><el-select v-model="form.dept" :disabled="editing" clearable filterable allow-create style="width: 260px"><el-option v-for="o in orgs" :key="o.id" :label="o.name" :value="o.name" /></el-select></el-form-item>
      </el-form>
    </div>

    <div class="am-card form-section">
      <div class="am-card-title">💻 设备信息</div>
      <el-form :model="form" label-width="130px" :inline="true">
        <el-form-item label="品牌"><el-input v-model="form.brand" style="width: 260px" /></el-form-item>
        <el-form-item label="型号"><el-input v-model="form.model" style="width: 260px" /></el-form-item>
        <el-form-item label="序列号"><el-input v-model="form.serialNo" style="width: 260px" /></el-form-item>
        <el-form-item label="规格"><el-input v-model="form.spec" style="width: 260px" /></el-form-item>
        <el-form-item label="存放位置"><el-input v-model="form.location" style="width: 260px" /></el-form-item>
        <el-form-item label="辅助配件"><el-input v-model="form.accessories" style="width: 260px" /></el-form-item>
        <el-form-item label="采购批次"><el-input v-model="form.batchNumber" style="width: 260px" /></el-form-item>
        <el-form-item label="配置参数"><el-input v-model="form.configParams" style="width: 540px" /></el-form-item>
        <el-form-item label="保修截止"><el-date-picker v-model="form.warrantyEndDate" type="date" value-format="YYYY-MM-DD" style="width: 260px" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="form.remark" style="width: 540px" /></el-form-item>
      </el-form>
    </div>

    <div class="am-card form-section">
      <div class="am-card-title">💰 采购信息</div>
      <el-form :model="form" label-width="130px" :inline="true">
        <el-form-item label="采购金额"><el-input-number v-model="form.purchasePrice" :min="0" :precision="2" style="width: 260px" /></el-form-item>
        <el-form-item label="原值"><el-input-number v-model="form.originalValue" :min="0" :precision="2" style="width: 260px" /></el-form-item>
        <el-form-item label="残值"><el-input-number v-model="form.residualValue" :min="0" :precision="2" style="width: 260px" /></el-form-item>
        <el-form-item label="净值"><el-input-number v-model="form.netValue" :min="0" :precision="2" style="width: 260px" /></el-form-item>
        <el-form-item label="折旧方法">
          <el-select v-model="form.depreciationMethod" style="width: 260px"><el-option label="平均年限法" value="平均年限法" /><el-option label="工作量法" value="工作量法" /><el-option label="双倍余额递减法" value="双倍余额递减法" /></el-select>
        </el-form-item>
        <el-form-item label="折旧月数"><el-input-number v-model="form.depreciationMonths" :min="0" style="width: 260px" /></el-form-item>
        <el-form-item label="采购日期"><el-date-picker v-model="form.purchaseDate" type="date" value-format="YYYY-MM-DD" style="width: 260px" /></el-form-item>
        <el-form-item label="供应商">
          <el-select v-model="form.supplierId" clearable style="width: 200px"><el-option v-for="s in suppliers" :key="s.id" :label="s.name" :value="s.id" /></el-select>
          <el-button link type="primary" @click="supplierVisible = true">新增供应商</el-button>
        </el-form-item>
      </el-form>
    </div>

    <div class="am-card form-section">
      <div class="am-card-title">🔧 工具信息</div>
      <el-form :model="form" label-width="130px" :inline="true">
        <el-form-item label="是否工具类"><el-select v-model="form.isTool" style="width: 260px"><el-option label="否" :value="0" /><el-option label="是" :value="1" /></el-select></el-form-item>
        <el-form-item label="使用次数"><el-input-number v-model="form.toolUsageCount" :min="0" style="width: 260px" /></el-form-item>
        <el-form-item label="维护日期"><el-date-picker v-model="form.toolLastMaintain" type="date" value-format="YYYY-MM-DD" style="width: 260px" /></el-form-item>
        <el-form-item label="维护周期(天)"><el-input-number v-model="form.toolMaintenanceCycle" :min="0" style="width: 260px" /></el-form-item>
        <el-form-item label="磨损等级">
          <el-select v-model="form.wearLevel" clearable style="width: 260px"><el-option v-for="w in ['全新','轻微磨损','中度磨损','严重磨损']" :key="w" :label="w" :value="w" /></el-select>
        </el-form-item>
      </el-form>
      <div class="am-toolbar"><div class="spacer"></div><el-button type="primary" @click="save">💾 保存</el-button><el-button @click="router.push('/assets')">取消</el-button></div>
    </div>

    <el-dialog v-model="supplierVisible" title="新增供应商" width="480px">
      <el-form :model="supplierForm" label-width="90px">
        <el-form-item label="供应商名称 *"><el-input v-model="supplierForm.name" /></el-form-item>
        <el-form-item label="联系人"><el-input v-model="supplierForm.contact" /></el-form-item>
        <el-form-item label="电话"><el-input v-model="supplierForm.phone" /></el-form-item>
        <el-form-item label="地址"><el-input v-model="supplierForm.address" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="supplierVisible = false">取消</el-button><el-button type="primary" @click="saveSupplier">保存</el-button></template>
    </el-dialog>
  </div>
</template>

<style scoped>
.form-section { margin-bottom: 14px; }
</style>
