<script setup>
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { assetApi, genericApi, publicApi, fileApi } from '../api'
import { useUserStore } from '../store/user'

const route = useRoute()
const router = useRouter()
const editing = computed(() => route.meta.mode === 'edit')
const form = ref({ status: '在库', isTool: false })
const orgs = ref([])
const categories = ref([])
const statuses = ref([])
const suppliers = ref([])
const userStore = useUserStore()
const personKeyword = ref('')
const persons = ref([])
const uploadHeaders = computed(() => ({ Authorization: `Bearer ${localStorage.getItem('am_token') || ''}` }))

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
  try { persons.value = (await publicApi.search(personKeyword.value)).persons || [] } catch { persons.value = [] }
}

function onUpload(response) {
  if (response?.code !== 0) { ElMessage.error(response?.message || '上传失败'); return }
  form.value.accessories = [form.value.accessories, response.data.hostPath].filter(Boolean).join(',')
  ElMessage.success('附件已上传')
}

function openPersonPopup() {
  const w = 800, h = 600
  const left = (screen.width - w) / 2, top = (screen.height - h) / 2
  window.open('/persons/select', 'personSelect', `width=${w},height=${h},scrollbars=yes,left=${left},top=${top}`)
}
function onPersonMessage(event) {
  if (event.data?.type === 'person_selected' && event.data.name) {
    form.value.keeper = event.data.name
    if (event.data.dept) form.value.dept = event.data.dept
    if (!persons.value.some(p => p.name === event.data.name)) {
      persons.value.push({ name: event.data.name, jobNumber: event.data.jobNumber, dept: event.data.dept })
    }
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

watch(() => form.value.categoryId, () => { if (!editing.value && !form.value.assetNo) previewNo() })

onMounted(async () => {
  await loadOptions()
  if (!editing.value) return
  try { form.value = { ...await assetApi.get(route.params.id) } } catch { /* 请求层已提示 */ }
})

async function save() {
  if (!form.value.name) { ElMessage.warning('资产名称必填'); return }
  if (!form.value.orgId) { ElMessage.warning('所属组织必填'); return }
  if (!form.value.categoryId) { ElMessage.warning('资产分类必填'); return }
  try {
    if (editing.value) await assetApi.update(route.params.id, form.value)
    else await assetApi.create(form.value)
    ElMessage.success('已保存')
    router.push('/assets')
  } catch (error) { ElMessage.error(error.message || '保存失败') }
}
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <div class="am-toolbar"><div class="am-card-title">{{ editing ? '编辑资产' : '新增资产' }}</div><div class="spacer"></div><el-button @click="router.push('/assets')">返回列表</el-button></div>
      <el-form :model="form" label-width="110px" :inline="true">
        <el-form-item label="资产编号"><el-input v-model="form.assetNo" placeholder="留空自动生成" /><el-button link type="primary" @click="previewNo">生成</el-button></el-form-item>
        <el-form-item label="资产名称"><el-input v-model="form.name" /></el-form-item>
        <el-form-item label="组织"><el-select v-model="form.orgId" filterable style="width: 180px"><el-option v-for="o in orgs" :key="o.id" :label="o.name" :value="o.id" /></el-select></el-form-item>
        <el-form-item label="分类"><el-select v-model="form.categoryId" filterable style="width: 180px"><el-option v-for="c in categories" :key="c.id" :label="c.name" :value="c.id" /></el-select></el-form-item>
        <el-form-item label="状态"><el-select v-model="form.status" style="width: 140px"><el-option v-for="s in statuses" :key="s.id" :label="s.name" :value="s.name" /></el-select></el-form-item>
        <el-form-item label="固定资产号"><el-input v-model="form.fixedAssetNumber" /></el-form-item>
        <el-form-item label="登记日期"><el-date-picker v-model="form.registerDate" type="date" value-format="YYYY-MM-DD" /></el-form-item>
        <el-form-item label="品牌"><el-input v-model="form.brand" /></el-form-item>
        <el-form-item label="型号"><el-input v-model="form.model" /></el-form-item>
        <el-form-item label="序列号"><el-input v-model="form.serialNo" /></el-form-item>
        <el-form-item label="规格"><el-input v-model="form.spec" /></el-form-item>
        <el-form-item label="存放位置"><el-input v-model="form.location" /></el-form-item>
        <el-form-item label="附件">
          <el-upload :action="fileApi.uploadUrl" :headers="uploadHeaders" :show-file-list="false" :on-success="onUpload">
            <el-button>上传附件</el-button>
          </el-upload>
          <div class="am-muted">{{ form.accessories || '未上传' }}</div>
        </el-form-item>
        <el-form-item label="批次号"><el-input v-model="form.batchNumber" /></el-form-item>
        <el-form-item label="质保到期"><el-date-picker v-model="form.warrantyEndDate" type="date" value-format="YYYY-MM-DD" /></el-form-item>
        <el-form-item label="配置参数"><el-input v-model="form.configParams" /></el-form-item>
        <el-form-item label="购置价格"><el-input-number v-model="form.purchasePrice" :min="0" :precision="2" /></el-form-item>
        <el-form-item label="原值"><el-input-number v-model="form.originalValue" :min="0" :precision="2" /></el-form-item>
        <el-form-item label="净值"><el-input-number v-model="form.netValue" :min="0" :precision="2" /></el-form-item>
        <el-form-item label="购置日期"><el-date-picker v-model="form.purchaseDate" type="date" value-format="YYYY-MM-DD" /></el-form-item>
        <el-form-item label="供应商"><el-select v-model="form.supplierId" filterable style="width: 180px"><el-option v-for="s in suppliers" :key="s.id" :label="s.name" :value="s.id" /></el-select></el-form-item>
        <el-form-item label="领用人">
          <el-input v-model="personKeyword" placeholder="搜索姓名/工号" style="width: 150px" @keyup.enter="searchPerson" />
          <el-button link type="primary" @click="searchPerson">搜索</el-button>
          <el-button link type="primary" @click="openPersonPopup">弹窗选择</el-button>
          <el-select v-model="form.keeper" filterable allow-create placeholder="选择或输入" style="width: 180px">
            <el-option v-for="p in persons" :key="p.id || p.jobNumber || p.name" :label="p.jobNumber ? `${p.name}（${p.jobNumber}）` : p.name" :value="p.name" />
            <el-option v-for="k in keepers" :key="'k' + k" :label="k" :value="k" />
          </el-select>
        </el-form-item>
        <el-form-item label="使用部门"><el-input v-model="form.dept" /></el-form-item>
        <el-form-item label="是否工具"><el-switch v-model="form.isTool" /></el-form-item>
        <el-form-item label="磨损等级"><el-input v-model="form.wearLevel" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="form.remark" style="width: 460px" /></el-form-item>
      </el-form>
      <el-button type="primary" @click="save">保存</el-button>
    </div>
  </div>
</template>
