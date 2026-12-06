<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { operationApi, publicApi, fileApi } from '../api'
import { useUserStore } from '../store/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const editing = computed(() => route.meta.mode === 'edit')
const assets = ref([])
const keyword = ref('')
const form = ref({ repairType: '故障', repairMethod: '送修', repairResult: 'completed', afterRepair: 'storage' })
const uploadHeaders = computed(() => ({ Authorization: `Bearer ${localStorage.getItem('am_token') || ''}` }))

async function searchAsset() {
  try {
    const data = await publicApi.search(keyword.value)
    assets.value = data.assets || []
  } catch { assets.value = [] }
}

function onUpload(response) {
  if (response?.code !== 0) { ElMessage.error(response?.message || '上传失败'); return }
  form.value.attachments = [form.value.attachments, response.data.hostPath].filter(Boolean).join(',')
  ElMessage.success('附件已上传')
}

onMounted(async () => {
  if (!userStore.profile?.name && form.value.handler == null) form.value.handler = ''
  if (!editing.value) {
    const assetId = route.query.asset_id
    if (assetId) {
      form.value.assetId = Number(assetId) || assetId
      try {
        const data = await publicApi.search(String(assetId))
        const found = (data.assets || []).find(a => String(a.id) === String(assetId))
        if (found) form.value.assetId = found.id
      } catch { /* 保留 query 传入的 id */ }
    }
    await searchAsset()
    return
  }
  try {
    const rows = await operationApi.repairs({})
    const row = rows.find(r => String(r.id) === String(route.params.id))
    if (row) form.value = { ...row }
  } catch { /* 请求层已提示 */ }
})

async function save() {
  try {
    if (!editing.value && !form.value.assetId) { ElMessage.warning('请选择资产'); return }
    if (!form.value.repairDate) form.value.repairDate = new Date().toISOString().slice(0, 10)
    if (!form.value.handler) form.value.handler = userStore.profile?.name || 'system'
    if (editing.value) {
      await operationApi.saveRepair(form.value)
    } else {
      await operationApi.startRepair(form.value)
    }
    ElMessage.success('已保存')
    router.push('/repairs')
  } catch (error) { ElMessage.error(error.message || '保存失败') }
}
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <div class="am-card-title">{{ editing ? '编辑维修' : '新建维修' }}</div>
      <template v-if="!editing">
        <div class="am-toolbar">
          <el-input v-model="keyword" placeholder="资产编号 / 名称" style="width: 260px" @keyup.enter="searchAsset" />
          <el-button @click="searchAsset">搜索</el-button>
        </div>
        <el-select v-model="form.assetId" filterable placeholder="选择资产" style="width: 320px">
          <el-option v-for="a in assets" :key="a.id" :label="`${a.assetNo} ${a.name}`" :value="a.id" />
        </el-select>
      </template>
      <el-form :model="form" label-width="100px" style="margin-top: 16px" :inline="true">
        <el-form-item label="维修类型"><el-select v-model="form.repairType" style="width: 180px"><el-option label="日常" value="日常" /><el-option label="故障" value="故障" /><el-option label="预防性" value="预防性" /><el-option label="大修" value="大修" /></el-select></el-form-item>
        <el-form-item label="送修日期"><el-date-picker v-model="form.repairDate" type="date" value-format="YYYY-MM-DD" style="width: 180px" /></el-form-item>
        <el-form-item label="维修方式"><el-select v-model="form.repairMethod" style="width: 180px"><el-option label="送修" value="送修" /><el-option label="维修商自取" value="维修商自取" /></el-select></el-form-item>
        <el-form-item label="维修单位"><el-input v-model="form.repairVendor" style="width: 180px" /></el-form-item>
        <el-form-item label="经办人"><el-input v-model="form.handler" style="width: 180px" /></el-form-item>
        <el-form-item label="故障描述"><el-input v-model="form.repairDesc" style="width: 460px" /></el-form-item>
        <template v-if="editing">
          <el-form-item label="维修结果"><el-select v-model="form.repairResult" style="width: 180px"><el-option label="完成" value="completed" /><el-option label="失败" value="failed" /><el-option label="维修中" value="pending" /></el-select></el-form-item>
          <el-form-item label="维修费用"><el-input-number v-model="form.repairCost" :min="0" :precision="2" /></el-form-item>
          <el-form-item label="完成日期"><el-date-picker v-model="form.repairCompleteDate" type="date" value-format="YYYY-MM-DD" style="width: 180px" /></el-form-item>
          <el-form-item label="修后去向"><el-select v-model="form.afterRepair" style="width: 180px"><el-option label="回库" value="storage" /><el-option label="归还使用人" value="return" /></el-select></el-form-item>
          <el-form-item label="结果说明"><el-input v-model="form.repairResultDesc" style="width: 460px" /></el-form-item>
        </template>
        <el-form-item label="附件">
          <el-upload :action="fileApi.uploadUrl" :headers="uploadHeaders" :show-file-list="false" :on-success="onUpload">
            <el-button>上传附件</el-button>
          </el-upload>
          <div class="am-muted">{{ form.attachments || '未上传' }}</div>
        </el-form-item>
      </el-form>
      <div class="am-toolbar"><el-button @click="router.push('/repairs')">返回</el-button><div class="spacer"></div><el-button type="primary" @click="save">保存</el-button></div>
    </div>
  </div>
</template>
