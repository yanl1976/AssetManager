<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { assetApi, genericApi, operationApi, publicApi, personApi } from '../api'
import OrgFilter from '../components/OrgFilter.vue'

const transactions = ref([])
const orgId = ref(null)
const loading = ref(false)
const assets = ref([])
const organizations = ref([])
const dialog = ref({ visible: false, mode: 'borrow' })
const form = ref({ assetId: null, toUser: '', toDept: '', fromOrg: null, toOrg: null, applyDate: '', handler: '张东', remark: '' })
const personResults = ref([])

const titles = { borrow: '借用登记', return: '归还登记', transfer: '转让登记' }

async function searchPerson(kw) {
  if (!kw) { personResults.value = []; return }
  try { personResults.value = await personApi.search(kw) || [] } catch { personResults.value = [] }
}
function pickPerson(p) {
  form.value.toUser = p.name
  form.value.toPersonId = p.id || null
  form.value.toDept = p.dept || p.orgName || ''
  personResults.value = []
}

async function load() {
  loading.value = true
  try {
    transactions.value = await operationApi.transactions({ orgId: orgId.value || undefined })
  } catch {
    transactions.value = []
  } finally {
    loading.value = false
  }
}

async function loadOptions() {
  try {
    const [a, o] = await Promise.all([assetApi.page({ current: 1, size: 200 }), genericApi.list('organizations')])
    assets.value = a.records || []
    organizations.value = o || []
  } catch { /* 已在请求层提示 */ }
}

function open(mode) {
  dialog.value = { visible: true, mode }
  form.value = { assetId: null, toUser: '', toDept: '', fromOrg: null, toOrg: null, applyDate: '', handler: '张东', remark: '' }
  personResults.value = []
}

async function submit() {
  if (!form.value.assetId) { ElMessage.warning('请选择资产'); return }
  try {
    if (dialog.value.mode === 'borrow') await operationApi.borrow(form.value)
    else if (dialog.value.mode === 'return') await operationApi.returnAsset(form.value)
    else await operationApi.transfer(form.value)
    ElMessage.success('登记成功')
    dialog.value.visible = false
    await Promise.all([load(), loadOptions()])
  } catch (error) {
    ElMessage.error(error.message || '登记失败')
  }
}

onMounted(() => { load(); loadOptions() })
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <div class="am-toolbar">
        <el-button v-perm="'asset_borrow'" type="primary" @click="open('borrow')">借用登记</el-button>
        <el-button v-perm="'asset_return'" @click="open('return')">归还登记</el-button>
        <el-button v-perm="'asset_edit'" @click="open('transfer')">转让登记</el-button>
        <OrgFilter v-model="orgId" width="180px" @change="load" />
        <div class="spacer"></div>
        <el-button @click="load">刷新</el-button>
      </div>
      <div v-if="loading" class="am-card"><el-skeleton :rows="5" animated /></div>
      <div v-else-if="!transactions.length" class="am-empty">暂无流转记录</div>
      <div v-else class="am-table-wrap">
        <el-table :data="transactions" stripe border>
          <el-table-column prop="assetId" label="资产ID" width="100" />
          <el-table-column prop="transactionType" label="类型" width="110" />
          <el-table-column prop="fromStatus" label="前状态" />
          <el-table-column prop="toStatus" label="后状态" />
          <el-table-column prop="fromUser" label="交出人" />
          <el-table-column prop="toUser" label="接收人" />
          <el-table-column prop="handler" label="经办人" />
          <el-table-column prop="applyDate" label="申请日期" />
          <el-table-column prop="approvalStatus" label="审批" width="100" />
          <el-table-column prop="remark" label="备注" min-width="160" />
        </el-table>
      </div>
    </div>

    <el-dialog v-model="dialog.visible" :title="titles[dialog.mode]" width="560px">
      <el-form :model="form" label-width="100px">
        <el-form-item label="资产">
          <el-select v-model="form.assetId" filterable placeholder="选择资产" style="width: 100%">
            <el-option v-for="a in assets" :key="a.id" :label="`${a.assetNo} ${a.name}（${a.status}）`" :value="a.id" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="dialog.mode !== 'return'" label="接收人 *">
          <el-input v-model="form.toUser" placeholder="输入姓名搜索..." @input="searchPerson" />
          <div v-if="personResults.length" class="search-dropdown"><div v-for="p in personResults" :key="p.name" @click="pickPerson(p)">{{ p.name }} {{ p.dept || p.orgName || '' }}</div></div>
        </el-form-item>
        <el-form-item v-if="dialog.mode !== 'return'" label="使用部门"><el-input v-model="form.toDept" placeholder="选中接收人后自动带出" /></el-form-item>
        <el-form-item v-if="dialog.mode !== 'return'" label="原组织"><el-select v-model="form.fromOrg" clearable style="width: 100%"><el-option v-for="o in organizations" :key="o.id" :label="o.name" :value="o.id" /></el-select></el-form-item>
        <el-form-item v-if="dialog.mode !== 'return'" label="目标组织"><el-select v-model="form.toOrg" clearable style="width: 100%"><el-option v-for="o in organizations" :key="o.id" :label="o.name" :value="o.id" /></el-select></el-form-item>
        <el-form-item v-if="dialog.mode === 'return'" label="操作人"><el-input v-model="form.handler" /></el-form-item>
        <el-form-item label="日期"><el-date-picker v-model="form.applyDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="form.remark" type="textarea" :rows="3" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="dialog.visible = false">取消</el-button><el-button type="primary" @click="submit">提交</el-button></template>
    </el-dialog>
  </div>
</template>
