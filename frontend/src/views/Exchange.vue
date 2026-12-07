<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { operationApi, publicApi, stockApi, personApi } from '../api'
import { useUserStore } from '../store/user'

const router = useRouter()
const userStore = useUserStore()
const oldAssets = ref([])
const newAssets = ref([])
const items = ref([])
const employeeKeyword = ref('')
const persons = ref([])
const newToolSource = ref('asset')
const selectedOldIds = ref([])
const selectedItemIds = ref([])
const form = ref({ applicant: '', reason: '', oldWearLevel: '未评估' })
const wearLevels = ['未评估', '全新', '轻微', '中度', '严重', '完全报废', '损坏', '过时']

const keepers = computed(() => {
  const set = new Set()
  if (form.value.applicant) set.add(form.value.applicant)
  persons.value.forEach(p => { if (p.name) set.add(p.name) })
  return [...set]
})

async function searchEmployee() {
  try { persons.value = await personApi.search(employeeKeyword.value) || [] }
  catch { persons.value = [] }
}

async function loadOldAssets() {
  if (!form.value.applicant) { oldAssets.value = []; return }
  try { oldAssets.value = await publicApi.personAssets(form.value.applicant) || [] }
  catch { oldAssets.value = [] }
}

function onApplicantChange() { loadOldAssets() }

async function loadNewTools() {
  try {
    if (newToolSource.value === 'asset') {
      const data = await publicApi.search('')
      newAssets.value = data.assets || []
    } else {
      items.value = await stockApi.items({}) || []
    }
  } catch { newAssets.value = []; items.value = [] }
}

async function submit() {
  if (!selectedOldIds.value.length && !form.value.oldAssetId) { ElMessage.warning('请选择交回的旧工具'); return }
  if (!form.value.applicant) { ElMessage.warning('请填写申请人'); return }
  const payload = { ...form.value }
  payload.oldAssetIds = selectedOldIds.value.join(',')
  if (newToolSource.value === 'asset') { payload.newItemId = null; payload.newItemName = ''; payload.newItemIds = '' }
  else {
    payload.newAssetId = null
    payload.newItemIds = selectedItemIds.value.join(',')
    payload.newItemName = items.value.filter(i => selectedItemIds.value.map(String).includes(String(i.id))).map(i => i.name).join(',')
  }
  try {
    await operationApi.applyExchange(payload)
    ElMessage.success('申请已提交，等待审批')
    router.push('/tool/exchange/list')
  } catch (error) { ElMessage.error(error.message || '提交失败') }
}

onMounted(() => { loadNewTools(); if (!form.value.applicant) form.value.applicant = userStore.profile?.name || '' })
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <div class="am-toolbar">
        <div class="am-card-title">🔄 工具以旧换新</div>
        <div class="spacer"></div>
        <el-button @click="router.push('/tool/exchange/list')">申请列表</el-button>
      </div>
      <el-form :model="form" label-width="110px">
        <el-form-item label="申请人">
          <el-input v-model="employeeKeyword" placeholder="搜索姓名/工号" style="width: 200px" @keyup.enter="searchEmployee" />
          <el-button link type="primary" @click="searchEmployee">搜索</el-button>
          <el-select v-model="form.applicant" filterable allow-create placeholder="选择或输入员工" style="width: 220px" @change="onApplicantChange">
            <el-option v-for="p in persons" :key="p.id || p.name" :label="p.jobNumber ? `${p.name}（${p.jobNumber}）` : p.name" :value="p.name" />
            <el-option v-for="k in keepers" :key="'k' + k" :label="k" :value="k" />
          </el-select>
        </el-form-item>
        <el-form-item label="交回旧工具">
          <el-select v-model="selectedOldIds" multiple filterable placeholder="可多选旧工具" style="width: 380px">
            <el-option v-for="a in oldAssets" :key="a.id" :label="`${a.assetNo} ${a.name}`" :value="a.id" />
          </el-select>
          <div v-if="!oldAssets.length" class="am-muted">选择申请人后自动列出其领用设备</div>
        </el-form-item>
        <el-form-item label="旧物磨损">
          <el-select v-model="form.oldWearLevel" style="width: 220px"><el-option v-for="w in wearLevels" :key="w" :label="w" :value="w" /></el-select>
        </el-form-item>
        <el-form-item label="新工具来源">
          <el-radio-group v-model="newToolSource" @change="loadNewTools">
            <el-radio-button value="asset">资产库</el-radio-button>
            <el-radio-button value="stock">物资库存</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="newToolSource === 'asset'" label="新资产">
          <el-select v-model="form.newAssetId" filterable clearable placeholder="选择新资产" style="width: 320px">
            <el-option v-for="a in newAssets" :key="a.id" :label="`${a.assetNo} ${a.name}`" :value="a.id" />
          </el-select>
        </el-form-item>
        <el-form-item v-else label="新物资">
          <el-select v-model="selectedItemIds" multiple filterable placeholder="可多选库存物资" style="width: 380px">
            <el-option v-for="i in items" :key="i.id" :label="i.name" :value="i.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="更换原因"><el-input v-model="form.reason" type="textarea" :rows="3" /></el-form-item>
      </el-form>
      <div class="am-toolbar"><div class="spacer"></div><el-button v-perm="'tool_exchange'" type="primary" @click="submit">提交申请</el-button></div>
    </div>
  </div>
</template>
