<script setup>
import { computed, onMounted, ref, watch } from 'vue'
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
const activeStep = ref('1')
const repairId = ref(editing.value ? route.params.id : null)
const form = ref({ repairType: '故障维修', repairMethod: '送修', repairResult: 'completed', afterRepair: 'return' })
const finishForm = ref({ repairResult: 'completed', afterRepair: 'return' })
const uploadTarget = ref('start')
const uploadHeaders = computed(() => ({ Authorization: `Bearer ${localStorage.getItem('am_token') || ''}` }))

async function searchAsset() {
  try {
    const data = await publicApi.search(keyword.value)
    assets.value = data.assets || []
  } catch { assets.value = [] }
}

function onUpload(response) {
  if (response?.code !== 0) { ElMessage.error(response?.message || '上传失败'); return }
  const target = uploadTarget.value === 'finish' ? finishForm : form
  target.value.attachments = [target.value.attachments, response.data.hostPath].filter(Boolean).join(',')
  ElMessage.success('附件已上传')
}

onMounted(async () => {
  if (!form.value.handler) form.value.handler = userStore.profile?.name || ''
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
    if (row) {
      form.value = { ...row }
      finishForm.value = {
        id: row.id, repairResult: row.repairResult || 'completed', afterRepair: row.afterRepair || 'return',
        repairCost: row.repairCost, repairCompleteDate: row.repairCompleteDate,
        repairResultDesc: row.repairResultDesc, attachments: row.attachments,
      }
    }
  } catch { /* 请求层已提示 */ }
})

async function saveStart() {
  if (!form.value.assetId) { ElMessage.warning('请选择资产'); return }
  if (!form.value.repairDate) form.value.repairDate = new Date().toISOString().slice(0, 10)
  if (!form.value.handler) form.value.handler = userStore.profile?.name || 'system'
  try {
    if (editing.value) {
      await operationApi.saveRepair(form.value)
      ElMessage.success('送修信息已保存')
    } else {
      const id = await operationApi.startRepair(form.value)
      repairId.value = id
      finishForm.value.id = id
      ElMessage.success('送修登记已提交，请填写维修结果')
      activeStep.value = '2'
    }
  } catch (error) { ElMessage.error(error.message || '保存失败') }
}

async function saveFinish() {
  if (!repairId.value) { ElMessage.warning('请先完成送修登记'); return }
  try {
    await operationApi.finishRepair({ ...finishForm.value, id: repairId.value })
    ElMessage.success('维修结果已保存')
    if (finishForm.value.repairResult === 'failed' && form.value.assetId) {
      router.push(`/assets/scrap?asset_id=${form.value.assetId}`)
    } else {
      router.push('/repairs')
    }
  } catch (error) { ElMessage.error(error.message || '保存失败') }
}

function back() { router.push('/repairs') }

watch(activeStep, (step) => { uploadTarget.value = step === '2' ? 'finish' : 'start' })
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <div class="am-toolbar"><div class="am-card-title">{{ editing ? '编辑维修' : '新建维修' }}</div><div class="spacer"></div><el-button @click="back">返回列表</el-button></div>
      <el-tabs v-model="activeStep">
        <el-tab-pane name="1">
          <template #label>📝 送修登记</template>
          <template v-if="!editing">
            <div class="am-toolbar">
              <el-input v-model="keyword" placeholder="资产编号 / 名称" style="width: 260px" @keyup.enter="searchAsset" />
              <el-button @click="searchAsset">搜索</el-button>
            </div>
            <el-select v-model="form.assetId" filterable placeholder="选择资产" style="width: 320px; margin-bottom: 12px">
              <el-option v-for="a in assets" :key="a.id" :label="`${a.assetNo} ${a.name}`" :value="a.id" />
            </el-select>
          </template>
          <el-form :model="form" label-width="100px" :inline="true">
            <el-form-item label="维修类型"><el-select v-model="form.repairType" style="width: 180px"><el-option label="日常维修" value="日常维修" /><el-option label="故障维修" value="故障维修" /><el-option label="预防性维修" value="预防性维修" /><el-option label="大修" value="大修" /></el-select></el-form-item>
            <el-form-item label="送修日期"><el-date-picker v-model="form.repairDate" type="date" value-format="YYYY-MM-DD" style="width: 180px" /></el-form-item>
            <el-form-item label="维修方式"><el-select v-model="form.repairMethod" style="width: 180px"><el-option label="送修" value="送修" /><el-option label="维修商自取" value="维修商自取" /></el-select></el-form-item>
            <el-form-item label="维修单位"><el-input v-model="form.repairVendor" style="width: 180px" /></el-form-item>
            <el-form-item label="经办人"><el-input v-model="form.handler" style="width: 180px" /></el-form-item>
            <el-form-item label="故障描述"><el-input v-model="form.repairDesc" style="width: 460px" /></el-form-item>
            <el-form-item label="送修附件">
              <el-upload :action="fileApi.uploadUrl" :headers="uploadHeaders" :show-file-list="false" :on-success="onUpload"><el-button>上传附件</el-button></el-upload>
              <div class="am-muted">{{ form.attachments || '未上传' }}</div>
            </el-form-item>
          </el-form>
          <div class="am-toolbar"><div class="spacer"></div><el-button type="primary" @click="saveStart">{{ editing ? '保存送修信息' : '提交送修并填写结果' }}</el-button></div>
        </el-tab-pane>
        <el-tab-pane name="2" :disabled="!repairId">
          <template #label>✅ 维修结果</template>
          <el-form :model="finishForm" label-width="100px" :inline="true">
            <el-form-item label="维修结果判定">
              <el-radio-group v-model="finishForm.repairResult">
                <el-radio value="completed">✅ 维修完成，设备已恢复正常</el-radio>
                <el-radio value="failed">❌ 无法修复，需报废</el-radio>
              </el-radio-group>
            </el-form-item>
            <template v-if="finishForm.repairResult === 'completed'">
              <el-form-item label="后续处理">
                <el-radio-group v-model="finishForm.afterRepair">
                  <el-radio value="return">归还给原领用人</el-radio>
                  <el-radio value="storage">直接入库</el-radio>
                </el-radio-group>
              </el-form-item>
              <el-form-item label="维修费用（元）"><el-input-number v-model="finishForm.repairCost" :min="0" :precision="2" placeholder="请输入维修费用" /></el-form-item>
            </template>
            <el-form-item label="完成日期"><el-date-picker v-model="finishForm.repairCompleteDate" type="date" value-format="YYYY-MM-DD" style="width: 180px" /></el-form-item>
            <el-form-item label="结果说明"><el-input v-model="finishForm.repairResultDesc" style="width: 460px" /></el-form-item>
            <el-form-item label="维修资料">
              <el-upload :action="fileApi.uploadUrl" :headers="uploadHeaders" :show-file-list="false" :on-success="onUpload"><el-button>上传资料</el-button></el-upload>
              <div class="am-muted">{{ finishForm.attachments || '未上传' }}</div>
            </el-form-item>
          </el-form>
          <div class="am-toolbar"><div class="spacer"></div><el-button type="primary" @click="saveFinish">确认维修结果</el-button></div>
        </el-tab-pane>
      </el-tabs>
    </div>
  </div>
</template>
