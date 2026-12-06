<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { assetApi, fileApi, operationApi } from '../api'

const router = useRouter()
const repairs = ref([])
const assets = ref([])
const loading = ref(false)
const startVisible = ref(false)
const finishVisible = ref(false)
const uploadTarget = ref('start')
const form = ref({})
const finishForm = ref({})
const uploadHeaders = computed(() => ({ Authorization: `Bearer ${localStorage.getItem('am_token') || ''}` }))

async function load() {
  loading.value = true
  try {
    repairs.value = await operationApi.repairs({})
  } catch {
    repairs.value = []
  } finally {
    loading.value = false
  }
}

async function loadAssets() {
  try {
    const data = await assetApi.page({ current: 1, size: 200 })
    assets.value = data.records || []
  } catch { /* 已在请求层提示 */ }
}

function openStart() {
  uploadTarget.value = 'start'
  form.value = { attachments: '' }
  startVisible.value = true
}

function openFinish(row) {
  uploadTarget.value = 'finish'
  finishForm.value = {
    id: row.id,
    repairResult: 'completed',
    afterRepair: 'storage',
    attachments: row.attachments || '',
    repairCost: row.repairCost,
  }
  finishVisible.value = true
}

function onUpload(response) {
  if (response?.code !== 0) {
    ElMessage.error(response?.message || '上传失败')
    return
  }
  const target = uploadTarget.value === 'finish' ? finishForm : form
  target.value.attachments = [target.value.attachments, response.data.hostPath].filter(Boolean).join(',')
  ElMessage.success('附件已上传')
}

async function submitStart() {
  if (!form.value.assetId) { ElMessage.warning('请选择资产'); return }
  try {
    await operationApi.startRepair(form.value)
    ElMessage.success('已送修')
    startVisible.value = false
    await Promise.all([load(), loadAssets()])
  } catch (error) {
    ElMessage.error(error.message || '送修失败')
  }
}

async function submitFinish() {
  try {
    await operationApi.finishRepair(finishForm.value)
    ElMessage.success('维修处理已提交')
    finishVisible.value = false
    await Promise.all([load(), loadAssets()])
  } catch (error) {
    ElMessage.error(error.message || '提交失败')
  }
}

async function remove(row) {
  await ElMessageBox.confirm('确认删除该维修记录？', '提示', { type: 'warning' })
  await operationApi.deleteRepair(row.id)
  ElMessage.success('已删除')
  load()
}

function assetLabel(id) {
  const asset = assets.value.find(a => String(a.id) === String(id))
  return asset ? `${asset.assetNo} ${asset.name}` : String(id)
}

function resultLabel(value) {
  return { pending: '维修中', completed: '已完成', failed: '维修失败' }[value] || value || '-'
}
function typeLabel(value) {
  return { '日常': '日常', '故障': '故障', '预防性': '预防性', '大修': '大修', daily: '日常', fault: '故障', preventive: '预防性', overhaul: '大修' }[value] || value || '-'
}

onMounted(() => { load(); loadAssets() })
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <div class="am-toolbar">
        <el-button v-perm="'repair_list'" type="primary" @click="router.push('/repairs/add')">新建维修</el-button>
        <el-button v-perm="'repair_list'" @click="openStart">快速送修</el-button>
        <div class="spacer"></div><el-button @click="load">刷新</el-button>
      </div>
      <div v-if="loading" class="am-card"><el-skeleton :rows="5" animated /></div>
      <div v-else-if="!repairs.length" class="am-empty">暂无维修记录</div>
      <div v-else class="am-table-wrap">
        <el-table :data="repairs" stripe border>
          <el-table-column label="资产" min-width="170"><template #default="{ row }">{{ assetLabel(row.assetId) }}</template></el-table-column>
          <el-table-column label="类型"><template #default="{ row }">{{ typeLabel(row.repairType) }}</template></el-table-column>
          <el-table-column prop="repairDate" label="维修日期" />
          <el-table-column prop="handler" label="经办人" />
          <el-table-column prop="repairCost" label="费用" />
          <el-table-column prop="repairVendor" label="维修单位" />
          <el-table-column label="结果" width="110"><template #default="{ row }"><el-tag :type="row.repairResult === 'completed' ? 'success' : row.repairResult === 'failed' ? 'danger' : 'warning'">{{ resultLabel(row.repairResult) }}</el-tag></template></el-table-column>
          <el-table-column prop="repairCompleteDate" label="完成日期" />
          <el-table-column label="附件" width="80"><template #default="{ row }">{{ row.attachments ? '有' : '-' }}</template></el-table-column>
          <el-table-column label="操作" width="130" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="router.push(`/repairs/view/${row.id}`)">详情</el-button>
              <el-button v-if="row.repairResult === 'pending'" v-perm="'repair_list'" link type="primary" @click="openFinish(row)">处理完成</el-button>
              <el-button v-if="row.repairResult !== 'pending'" v-perm="'repair_list'" link type="warning" @click="router.push(`/repairs/add?asset_id=${row.assetId}`)">二次维修</el-button>
              <el-button v-perm="'repair_list'" link type="danger" @click="remove(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <el-dialog v-model="startVisible" title="资产送修" width="760px">
      <el-form :model="form" label-width="100px" :inline="true">
        <el-form-item label="资产"><el-select v-model="form.assetId" filterable style="width: 220px"><el-option v-for="a in assets" :key="a.id" :label="`${a.assetNo} ${a.name}`" :value="a.id" /></el-select></el-form-item>
        <el-form-item label="类型"><el-input v-model="form.repairType" style="width: 220px" /></el-form-item>
        <el-form-item label="送修日期"><el-date-picker v-model="form.repairDate" type="date" value-format="YYYY-MM-DD" style="width: 220px" /></el-form-item>
        <el-form-item label="经办人"><el-input v-model="form.handler" style="width: 220px" /></el-form-item>
        <el-form-item label="维修单位"><el-input v-model="form.repairVendor" style="width: 220px" /></el-form-item>
        <el-form-item label="维修方式"><el-input v-model="form.repairMethod" style="width: 220px" /></el-form-item>
        <el-form-item label="送修说明"><el-input v-model="form.repairDesc" style="width: 460px" /></el-form-item>
        <el-form-item label="附件">
          <el-upload :action="fileApi.uploadUrl" :headers="uploadHeaders" :show-file-list="false" :on-success="onUpload">
            <el-button>上传附件</el-button>
          </el-upload>
          <div class="am-muted">{{ form.attachments || '未上传' }}</div>
        </el-form-item>
      </el-form>
      <template #footer><el-button @click="startVisible = false">取消</el-button><el-button type="primary" @click="submitStart">确认送修</el-button></template>
    </el-dialog>

    <el-dialog v-model="finishVisible" title="维修处理" width="560px">
      <el-form :model="finishForm" label-width="100px">
        <el-form-item label="维修结果">
          <el-select v-model="finishForm.repairResult" style="width: 100%">
            <el-option label="完成" value="completed" />
            <el-option label="失败" value="failed" />
          </el-select>
        </el-form-item>
        <template v-if="finishForm.repairResult === 'completed'">
          <el-form-item label="修后去向">
            <el-select v-model="finishForm.afterRepair" style="width: 100%">
              <el-option label="回库" value="storage" />
              <el-option label="归还使用人" value="return" />
            </el-select>
          </el-form-item>
          <el-form-item label="维修费用"><el-input-number v-model="finishForm.repairCost" :min="0" :precision="2" style="width: 100%" /></el-form-item>
        </template>
        <el-form-item label="完成日期"><el-date-picker v-model="finishForm.repairCompleteDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
        <el-form-item label="结果说明"><el-input v-model="finishForm.repairResultDesc" type="textarea" :rows="2" /></el-form-item>
        <el-form-item label="附件">
          <el-upload :action="fileApi.uploadUrl" :headers="uploadHeaders" :show-file-list="false" :on-success="onUpload">
            <el-button>上传附件</el-button>
          </el-upload>
          <div class="am-muted">{{ finishForm.attachments || '未上传' }}</div>
        </el-form-item>
      </el-form>
      <template #footer><el-button @click="finishVisible = false">取消</el-button><el-button type="primary" @click="submitFinish">提交</el-button></template>
    </el-dialog>
  </div>
</template>
