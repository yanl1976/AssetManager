<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { assetApi, genericApi, operationApi, publicApi, personApi } from '../api'
import { useUserStore } from '../store/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const asset = ref(null)
const transactions = ref([])
const repairs = ref([])
const orgs = ref([])
const categories = ref([])
const supplyInfo = ref({ prevId: null, nextId: null })
const isManager = computed(() => ['admin', 'device_manager'].includes(userStore.profile?.role))
const canRepair = computed(() => !['维修中', '已报废', '已处置'].includes(asset.value?.status))
const canScrap = computed(() => !['已报废', '已处置'].includes(asset.value?.status))

const borrowVisible = ref(false)
const returnVisible = ref(false)
const scrapVisible = ref(false)
const repairVisible = ref(false)
const personResults = ref([])
const borrowForm = ref({})
const returnForm = ref({})
const scrapForm = ref({})
const repairForm = ref({})

async function load() {
  try {
    asset.value = await assetApi.get(route.params.id)
    const page = await assetApi.page({ current: 1, size: 1000 })
    const list = page.records || []
    const idx = list.findIndex(a => String(a.id) === String(route.params.id))
    supplyInfo.value = {
      prevId: idx > 0 ? list[idx - 1].id : null,
      nextId: idx >= 0 && idx < list.length - 1 ? list[idx + 1].id : null,
    }
  } catch { asset.value = null }
  try { transactions.value = await operationApi.transactions({ assetId: route.params.id }) } catch { transactions.value = [] }
  try { repairs.value = await operationApi.repairs({ assetId: route.params.id }) } catch { repairs.value = [] }
  try {
    const [o, c] = await Promise.all([genericApi.list('organizations'), genericApi.list('asset-categories')])
    orgs.value = o || []; categories.value = c || []
  } catch { /* 忽略 */ }
}
function orgName(id) { return orgs.value.find(x => String(x.id) === String(id))?.name || '-' }
function categoryName(id) { return categories.value.find(x => String(x.id) === String(id))?.name || '-' }

function openBorrow() {
  borrowForm.value = { assetNo: asset.value.assetNo, assetName: asset.value.name, toUser: '', borrowDate: new Date().toISOString().slice(0, 10), remark: '' }
  personResults.value = []
  borrowVisible.value = true
}
function openReturn() {
  returnForm.value = { assetNo: asset.value.assetNo, assetName: asset.value.name, keeper: asset.value.keeper || '', handler: '张东', returnDate: new Date().toISOString().slice(0, 10), remark: '' }
  returnVisible.value = true
}
function openScrap() {
  scrapForm.value = { assetId: asset.value.id, assetNo: asset.value.assetNo, assetName: asset.value.name, scrapReason: '', assetCondition: '' }
  scrapVisible.value = true
}
function openRepair() {
  repairForm.value = { assetId: asset.value.id, assetNo: asset.value.assetNo, assetName: asset.value.name, repairType: '故障维修', repairDate: new Date().toISOString().slice(0, 10), repairMethod: '送修', repairVendor: '', repairDesc: '' }
  repairVisible.value = true
}
async function searchPerson(kw) {
  if (!kw) { personResults.value = []; return }
  try { personResults.value = await personApi.search(kw) || [] } catch { personResults.value = [] }
}
function pickPerson(p) {
  borrowForm.value.toUser = p.name
  borrowForm.value.toPersonId = p.id || null
  borrowForm.value.toDept = p.dept || p.orgName || ''
  personResults.value = []
}
function personOf(tx) {
  const t = tx.transactionType
  if (t === '借用' || t === '转让' || t === '维修领用') return tx.toUser || '-'
  if (t === '归还') {
    const to = tx.toUser || ''
    return to ? `${tx.fromUser || '-'} → ${to}` : (tx.fromUser || '-')
  }
  if (t === '送修' || t === '维修') return tx.fromUser || '-'
  return tx.toUser || tx.fromUser || '-'
}
function deptOf(tx) {
  const t = tx.transactionType
  if (t === '归还') {
    const to = tx.toDept || ''
    return to ? `${tx.fromDept || '-'} → ${to}` : (tx.fromDept || '-')
  }
  if (t === '借用' || t === '转让' || t === '维修领用') return tx.toDept
  return tx.fromDept
}
function typeTag(t) {
  return { '借用': 'primary', '归还': 'success', '转让': 'warning', '报废': 'danger', '送修': 'warning', '维修': 'info', '维修入库': 'success' }[t] || 'info'
}

async function doBorrow() {
  if (!borrowForm.value.toUser) { ElMessage.warning('请输入借用人'); return }
  try {
    await operationApi.borrow({ assetId: asset.value.id, toUser: borrowForm.value.toUser, toPersonId: borrowForm.value.toPersonId, toDept: borrowForm.value.toDept, applyDate: borrowForm.value.borrowDate, remark: borrowForm.value.remark })
    ElMessage.success('借用已提交'); borrowVisible.value = false; load()
  } catch (e) { ElMessage.error(e.message || '借用失败') }
}
async function doReturn() {
  try {
    await operationApi.returnAsset({ assetId: asset.value.id, handler: returnForm.value.handler || '张东', handleDate: returnForm.value.returnDate, remark: returnForm.value.remark })
    ElMessage.success('归还已提交'); returnVisible.value = false; load()
  } catch (e) { ElMessage.error(e.message || '归还失败') }
}
async function doScrap() {
  if (!scrapForm.value.scrapReason) { ElMessage.warning('请输入报废原因'); return }
  if (!scrapForm.value.assetCondition) { ElMessage.warning('请选择设备状况'); return }
  try {
    await operationApi.applyScrap({ ...scrapForm.value, applicant: userStore.profile?.name || '', applyDate: new Date().toISOString().slice(0, 10) })
    ElMessage.success('报废申请已提交'); scrapVisible.value = false; load()
  } catch (e) { ElMessage.error(e.message || '提交失败') }
}
async function doRepair() {
  try {
    await operationApi.startRepair(repairForm.value)
    ElMessage.success('送修登记已提交'); repairVisible.value = false; load()
  } catch (e) { ElMessage.error(e.message || '提交失败') }
}
function goRepairFailed() {
  repairVisible.value = false
  router.push(`/assets/scrap?asset_id=${asset.value.id}`)
}

onMounted(load)
</script>

<template>
  <div class="am-page">
    <div class="am-toolbar">
      <div class="am-card-title">📋 资产详情</div>
      <div class="spacer"></div>
      <el-button v-if="supplyInfo.prevId" @click="router.push(`/assets/view/${supplyInfo.prevId}`)">⬆️ 上一条</el-button>
      <el-button v-if="supplyInfo.nextId" @click="router.push(`/assets/view/${supplyInfo.nextId}`)">⬇️ 下一条</el-button>
      <el-button v-if="isManager" type="primary" @click="router.push(`/assets/edit/${asset?.id}`)">✏️ 编辑</el-button>
      <el-button @click="router.push('/assets')">← 返回列表</el-button>
    </div>
    <div v-if="!asset" class="am-empty">资产不存在</div>
    <template v-else>
      <div class="am-card detail-section">
        <div class="am-card-title">📋 基本信息</div>
        <el-descriptions :column="3" border>
          <el-descriptions-item label="资产编号">{{ asset.assetNo }}</el-descriptions-item>
          <el-descriptions-item label="资产名称">{{ asset.name }}</el-descriptions-item>
          <el-descriptions-item label="设备分类">{{ categoryName(asset.categoryId) }}</el-descriptions-item>
          <el-descriptions-item label="所属组织">{{ orgName(asset.orgId) }}</el-descriptions-item>
          <el-descriptions-item label="固定资产编号">{{ asset.fixedAssetNumber || '-' }}</el-descriptions-item>
          <el-descriptions-item label="入账日期">{{ asset.registerDate || '-' }}</el-descriptions-item>
          <el-descriptions-item label="采购批次">{{ asset.batchNumber || '-' }}</el-descriptions-item>
          <el-descriptions-item label="保修截止">{{ asset.warrantyEndDate || '-' }}</el-descriptions-item>
          <el-descriptions-item label="品牌">{{ asset.brand || '-' }}</el-descriptions-item>
          <el-descriptions-item label="型号">{{ asset.model || '-' }}</el-descriptions-item>
          <el-descriptions-item label="规格">{{ asset.spec || '-' }}</el-descriptions-item>
          <el-descriptions-item label="序列号">{{ asset.serialNo || '-' }}</el-descriptions-item>
          <el-descriptions-item label="配置参数" :span="3">{{ asset.configParams || '-' }}</el-descriptions-item>
          <el-descriptions-item label="辅助配件" :span="3">{{ asset.accessories || '-' }}</el-descriptions-item>
          <el-descriptions-item label="备注" :span="3">{{ asset.remark || '-' }}</el-descriptions-item>
        </el-descriptions>
      </div>
      <div class="am-card detail-section">
        <div class="am-card-title">💰 财务信息</div>
        <el-descriptions :column="3" border>
          <el-descriptions-item label="采购金额">{{ asset.purchasePrice ?? '-' }}</el-descriptions-item>
          <el-descriptions-item label="原值">{{ asset.originalValue ?? '-' }}</el-descriptions-item>
          <el-descriptions-item label="残值">{{ asset.residualValue ?? '-' }}</el-descriptions-item>
          <el-descriptions-item label="净值">{{ asset.netValue ?? '-' }}</el-descriptions-item>
          <el-descriptions-item label="已折旧">{{ asset.currentDepreciation ?? '-' }}</el-descriptions-item>
          <el-descriptions-item label="折旧方法">{{ asset.depreciationMethod || '-' }}</el-descriptions-item>
          <el-descriptions-item label="折旧月数">{{ asset.depreciationMonths ?? '-' }}</el-descriptions-item>
        </el-descriptions>
      </div>
      <div class="am-card detail-section">
        <div class="am-card-title">👤 使用信息</div>
        <el-descriptions :column="3" border>
          <el-descriptions-item label="状态">{{ asset.status }}</el-descriptions-item>
          <el-descriptions-item label="使用人">{{ asset.keeper || '-' }}</el-descriptions-item>
          <el-descriptions-item label="使用部门">{{ asset.dept || '-' }}</el-descriptions-item>
          <el-descriptions-item label="存放位置">{{ asset.location || '-' }}</el-descriptions-item>
        </el-descriptions>
      </div>
      <div class="am-card detail-section">
        <div class="am-card-title">🔧 工具信息</div>
        <el-descriptions :column="3" border>
          <el-descriptions-item label="是否工具">{{ asset.isTool === 1 ? '是' : '否' }}</el-descriptions-item>
          <el-descriptions-item label="使用次数">{{ asset.toolUsageCount ?? '-' }}</el-descriptions-item>
          <el-descriptions-item label="最近维护">{{ asset.toolLastMaintain || '-' }}</el-descriptions-item>
          <el-descriptions-item label="磨损等级">{{ asset.wearLevel || '-' }}</el-descriptions-item>
          <el-descriptions-item label="维护周期">{{ asset.toolMaintenanceCycle ?? '-' }} 天</el-descriptions-item>
        </el-descriptions>
      </div>
      <div class="am-card detail-section">
        <div class="am-card-title">⚡ 快捷操作</div>
        <div class="am-toolbar">
          <el-button v-if="isManager" @click="router.push(`/assets/edit/${asset.id}`)">✏️ 编辑资产</el-button>
          <el-button :disabled="asset?.status !== '在库'" @click="openBorrow">📥 资产借用</el-button>
          <el-button :disabled="asset?.status !== '已借出'" @click="openReturn">📤 资产归还</el-button>
          <el-button :disabled="!canRepair" @click="openRepair">🔧 设备维修</el-button>
          <el-button :disabled="!canScrap" @click="openScrap">🗑️ 资产报废</el-button>
        </div>
      </div>
      <div class="am-card detail-section">
        <div class="am-card-title">📜 变动记录</div>
        <el-table :data="transactions" stripe border size="small">
          <el-table-column label="日期" width="120"><template #default="{ row }">{{ row.handleDate || row.applyDate || '-' }}</template></el-table-column>
          <el-table-column label="类型" width="100"><template #default="{ row }"><el-tag :type="typeTag(row.transactionType)" effect="dark" size="small">{{ row.transactionType }}</el-tag></template></el-table-column>
          <el-table-column prop="fromStatus" label="原状态" width="100" />
          <el-table-column prop="toStatus" label="新状态" width="100" />
          <el-table-column label="借用人/归还人" min-width="120"><template #default="{ row }">{{ personOf(row) }}</template></el-table-column>
          <el-table-column label="所在部门" min-width="130"><template #default="{ row }">{{ deptOf(row) || '-' }}</template></el-table-column>
          <el-table-column prop="handler" label="操作人" width="110" />
          <el-table-column prop="remark" label="备注" min-width="150" />
        </el-table>
      </div>
      <div class="am-card detail-section">
        <div class="am-card-title">🔧 维修记录</div>
        <el-table :data="repairs" stripe border size="small">
          <el-table-column prop="repairDate" label="维修日期" />
          <el-table-column prop="repairType" label="维修类型" />
          <el-table-column prop="repairCost" label="维修费用" />
          <el-table-column prop="repairDesc" label="维修描述" />
          <el-table-column prop="handler" label="操作人" />
        </el-table>
      </div>
    </template>

    <el-dialog v-model="borrowVisible" title="资产借用" width="520px">
      <el-form :model="borrowForm" label-width="100px">
        <el-form-item label="资产编号"><el-input v-model="borrowForm.assetNo" readonly /></el-form-item>
        <el-form-item label="资产名称"><el-input v-model="borrowForm.assetName" readonly /></el-form-item>
        <el-form-item label="借用人 *">
          <el-input v-model="borrowForm.toUser" placeholder="输入姓名搜索..." @input="searchPerson" />
          <div v-if="personResults.length" class="search-dropdown"><div v-for="p in personResults" :key="p.name" @click="pickPerson(p)">{{ p.name }} {{ p.dept || '' }}</div></div>
        </el-form-item>
        <el-form-item label="所属部门"><el-input v-model="borrowForm.toDept" placeholder="选中借用人后自动带出" /></el-form-item>
        <el-form-item label="借用日期"><el-date-picker v-model="borrowForm.borrowDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="borrowForm.remark" placeholder="可选填写备注" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="borrowVisible = false">取消</el-button><el-button type="primary" @click="doBorrow">确认借用</el-button></template>
    </el-dialog>

    <el-dialog v-model="returnVisible" title="资产归还" width="520px">
      <el-form :model="returnForm" label-width="100px">
        <el-form-item label="资产编号"><el-input v-model="returnForm.assetNo" readonly /></el-form-item>
        <el-form-item label="资产名称"><el-input v-model="returnForm.assetName" readonly /></el-form-item>
        <el-form-item label="当前借用人"><el-input v-model="returnForm.keeper" readonly /></el-form-item>
        <el-form-item label="操作人"><el-input v-model="returnForm.handler" /></el-form-item>
        <el-form-item label="归还日期"><el-date-picker v-model="returnForm.returnDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="returnForm.remark" type="textarea" :rows="2" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="returnVisible = false">取消</el-button><el-button type="primary" @click="doReturn">确认归还</el-button></template>
    </el-dialog>

    <el-dialog v-model="scrapVisible" title="资产报废" width="520px">
      <el-form :model="scrapForm" label-width="100px">
        <el-form-item label="资产编号"><el-input v-model="scrapForm.assetNo" readonly /></el-form-item>
        <el-form-item label="资产名称"><el-input v-model="scrapForm.assetName" readonly /></el-form-item>
        <el-form-item label="报废原因 *"><el-input v-model="scrapForm.scrapReason" type="textarea" :rows="3" placeholder="请输入报废原因" /></el-form-item>
        <el-form-item label="设备状况 *">
          <el-select v-model="scrapForm.assetCondition" style="width: 100%">
            <el-option v-for="c in ['轻微磨损-仍可正常使用','中度磨损-需要维修','严重磨损-无法正常使用','完全报废-无法修复','损坏-因事故/故障损坏','过时-已淘汰无法使用']" :key="c" :label="c" :value="c" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer><el-button @click="scrapVisible = false">取消</el-button><el-button type="primary" @click="doScrap">确认报废</el-button></template>
    </el-dialog>

    <el-dialog v-model="repairVisible" title="设备维修" width="600px">
      <el-form :model="repairForm" label-width="100px">
        <el-form-item label="资产编号"><el-input v-model="repairForm.assetNo" readonly /></el-form-item>
        <el-form-item label="资产名称"><el-input v-model="repairForm.assetName" readonly /></el-form-item>
        <el-form-item label="维修类型"><el-select v-model="repairForm.repairType" style="width: 100%"><el-option v-for="t in ['日常维修','故障维修','预防性维修','大修']" :key="t" :label="t" :value="t" /></el-select></el-form-item>
        <el-form-item label="送修日期"><el-date-picker v-model="repairForm.repairDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
        <el-form-item label="送修方式"><el-select v-model="repairForm.repairMethod" style="width: 100%"><el-option label="送修" value="送修" /><el-option label="维修商自取" value="维修商自取" /></el-select></el-form-item>
        <el-form-item label="维修商"><el-input v-model="repairForm.repairVendor" placeholder="请输入维修商名称" /></el-form-item>
        <el-form-item label="故障描述"><el-input v-model="repairForm.repairDesc" type="textarea" :rows="3" placeholder="请描述故障原因" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="repairVisible = false">关闭</el-button><el-button type="primary" @click="doRepair">保存送修登记</el-button></template>
    </el-dialog>
  </div>
</template>

<style scoped>
.detail-section { margin-bottom: 12px; }
.search-dropdown { border: 1px solid var(--am-line); max-height: 150px; overflow: auto; }
.search-dropdown div { padding: 5px 10px; cursor: pointer; }
.search-dropdown div:hover { background: var(--am-bg-hover); }
</style>
