<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { operationApi } from '../api'

const tab = ref('已报废')
const rows = ref([])
const applications = ref([])
const loading = ref(false)
const disposeForm = ref({})
const disposeVisible = ref(false)

async function load() {
  loading.value = true
  try {
    rows.value = await operationApi.scrapWarehouse({ status: tab.value })
    applications.value = await operationApi.scrap({ status: 'approved' })
  } catch { rows.value = []; applications.value = [] } finally { loading.value = false }
}

function openDispose(row) {
  const app = applications.value.find(a => String(a.assetId) === String(row.id))
  disposeForm.value = { applicationId: app?.id, disposalMethod: '', disposalDate: '', disposalRemark: '' }
  if (!disposeForm.value.applicationId) { ElMessage.warning('未找到对应报废申请'); return }
  disposeVisible.value = true
}

async function submitDispose() {
  try {
    await operationApi.disposeScrap(disposeForm.value)
    ElMessage.success('处置已登记')
    disposeVisible.value = false
    load()
  } catch (error) { ElMessage.error(error.message || '处置失败') }
}

onMounted(load)
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <el-tabs v-model="tab" @tab-change="load">
        <el-tab-pane label="报废物资" name="已报废" />
        <el-tab-pane label="已处置" name="已处置" />
        <el-tab-pane label="废弃物资" name="已废弃" />
      </el-tabs>
      <div v-if="loading" class="am-card"><el-skeleton :rows="5" animated /></div>
      <div v-else-if="!rows.length" class="am-empty">仓库暂无记录</div>
      <el-table v-else :data="rows" stripe border>
        <el-table-column prop="assetNo" label="编号" />
        <el-table-column prop="name" label="名称" />
        <el-table-column prop="categoryName" label="分类" />
        <el-table-column prop="orgName" label="组织" />
        <el-table-column prop="originalValue" label="原值" />
        <el-table-column prop="scrapDate" label="报废日期" />
        <el-table-column prop="assetCondition" label="设备状况" />
        <el-table-column prop="disposalMethod" label="处置方式" />
        <el-table-column v-if="tab === '已报废'" label="操作" width="100"><template #default="{ row }"><el-button link type="warning" @click="openDispose(row)">处置</el-button></template></el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="disposeVisible" title="处置登记" width="520px">
      <el-form :model="disposeForm" label-width="100px">
        <el-form-item label="处置方式"><el-select v-model="disposeForm.disposalMethod" style="width: 100%"><el-option label="回收" value="recycle" /><el-option label="丢弃" value="discard" /><el-option label="变卖" value="sell" /></el-select></el-form-item>
        <el-form-item label="处置日期"><el-date-picker v-model="disposeForm.disposalDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="disposeForm.disposalRemark" type="textarea" :rows="2" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="disposeVisible = false">取消</el-button><el-button type="primary" @click="submitDispose">提交</el-button></template>
    </el-dialog>
  </div>
</template>
