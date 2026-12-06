<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { assetApi, fileApi, operationApi } from '../api'

const repairs = ref([])
const assets = ref([])
const loading = ref(false)
const dialogVisible = ref(false)
const form = ref({})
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

function openCreate() {
  form.value = { attachments: '' }
  dialogVisible.value = true
}

function onUpload(response) {
  if (response?.code === 0) {
    form.value.attachments = [form.value.attachments, response.data.hostPath].filter(Boolean).join(',')
    ElMessage.success('附件已上传')
  } else {
    ElMessage.error(response?.message || '上传失败')
  }
}

async function save() {
  if (!form.value.assetId) { ElMessage.warning('请选择资产'); return }
  try {
    await operationApi.saveRepair(form.value)
    ElMessage.success('保存成功')
    dialogVisible.value = false
    load()
  } catch (error) {
    ElMessage.error(error.message || '保存失败')
  }
}

async function remove(row) {
  await ElMessageBox.confirm('确认删除该维修记录？', '提示', { type: 'warning' })
  await operationApi.deleteRepair(row.id)
  ElMessage.success('已删除')
  load()
}

function assetLabel(id) {
  const asset = assets.value.find(a => a.id === id)
  return asset ? `${asset.assetNo} ${asset.name}` : String(id)
}

onMounted(() => { load(); loadAssets() })
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <div class="am-toolbar"><el-button type="primary" @click="openCreate">新增维修记录</el-button><div class="spacer"></div><el-button @click="load">刷新</el-button></div>
      <div v-if="loading" class="am-card"><el-skeleton :rows="5" animated /></div>
      <div v-else-if="!repairs.length" class="am-empty">暂无维修记录</div>
      <div v-else class="am-table-wrap">
        <el-table :data="repairs" stripe border>
          <el-table-column label="资产" min-width="170"><template #default="{ row }">{{ assetLabel(row.assetId) }}</template></el-table-column>
          <el-table-column prop="repairType" label="类型" />
          <el-table-column prop="repairDate" label="维修日期" />
          <el-table-column prop="handler" label="经办人" />
          <el-table-column prop="repairCost" label="费用" />
          <el-table-column prop="repairVendor" label="维修单位" />
          <el-table-column prop="repairResult" label="结果" />
          <el-table-column prop="repairCompleteDate" label="完成日期" />
          <el-table-column label="附件" width="90"><template #default="{ row }">{{ row.attachments ? '有' : '-' }}</template></el-table-column>
          <el-table-column label="操作" width="80" fixed="right"><template #default="{ row }"><el-button link type="danger" @click="remove(row)">删除</el-button></template></el-table-column>
        </el-table>
      </div>
    </div>

    <el-dialog v-model="dialogVisible" title="维修登记" width="760px">
      <el-form :model="form" label-width="100px" :inline="true">
        <el-form-item label="资产"><el-select v-model="form.assetId" filterable style="width: 220px"><el-option v-for="a in assets" :key="a.id" :label="`${a.assetNo} ${a.name}`" :value="a.id" /></el-select></el-form-item>
        <el-form-item label="类型"><el-input v-model="form.repairType" style="width: 220px" /></el-form-item>
        <el-form-item label="日期"><el-date-picker v-model="form.repairDate" type="date" value-format="YYYY-MM-DD" style="width: 220px" /></el-form-item>
        <el-form-item label="费用"><el-input-number v-model="form.repairCost" :min="0" :precision="2" style="width: 220px" /></el-form-item>
        <el-form-item label="经办人"><el-input v-model="form.handler" style="width: 220px" /></el-form-item>
        <el-form-item label="维修单位"><el-input v-model="form.repairVendor" style="width: 220px" /></el-form-item>
        <el-form-item label="维修方式"><el-input v-model="form.repairMethod" style="width: 220px" /></el-form-item>
        <el-form-item label="结果"><el-input v-model="form.repairResult" style="width: 220px" /></el-form-item>
        <el-form-item label="修后状态"><el-input v-model="form.afterRepair" style="width: 220px" /></el-form-item>
        <el-form-item label="完成日期"><el-date-picker v-model="form.repairCompleteDate" type="date" value-format="YYYY-MM-DD" style="width: 220px" /></el-form-item>
        <el-form-item label="说明"><el-input v-model="form.repairDesc" style="width: 460px" /></el-form-item>
        <el-form-item label="结果说明"><el-input v-model="form.repairResultDesc" style="width: 460px" /></el-form-item>
        <el-form-item label="附件">
          <el-upload :action="fileApi.uploadUrl" :headers="uploadHeaders" :show-file-list="false" :on-success="onUpload">
            <el-button>上传附件</el-button>
          </el-upload>
          <div class="am-muted">{{ form.attachments || '未上传' }}</div>
        </el-form-item>
      </el-form>
      <template #footer><el-button @click="dialogVisible = false">取消</el-button><el-button type="primary" @click="save">保存</el-button></template>
    </el-dialog>
  </div>
</template>
