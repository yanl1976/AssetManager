<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { assetApi, operationApi, genericApi, publicApi } from '../api'
import { useUserStore } from '../store/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const view = ref(route.path.includes('list') ? 'list' : 'apply')
const conditions = ['轻微磨损-仍可正常使用', '中度磨损-需要维修', '严重磨损-无法正常使用', '完全报废-无法修复', '损坏-因事故/故障损坏', '过时-已淘汰无法使用']

const assetNoInput = ref('')
const searchResults = ref([])
const currentAsset = ref(null)
const applyForm = ref({ assetId: null, assetNo: '', assetName: '', brandModel: '', categoryName: '', status: '', keeper: '', scrapReason: '', assetCondition: '' })

const applications = ref([])
const listStatus = ref('all')
const assets = ref([])
const categories = ref([])
const reviewVisible = ref(false)
const reviewForm = ref({})
const disposeVisible = ref(false)
const disposeForm = ref({})
const disposalMethods = [{ label: '♻️ 回收再利用', value: 'recycle' }, { label: '🗑️ 丢弃', value: 'discard' }, { label: '💰 变卖', value: 'sell' }]

async function loadOptions() {
  try {
    const [a, c] = await Promise.all([assetApi.page({ current: 1, size: 500 }), genericApi.list('asset-categories')])
    assets.value = a.records || []; categories.value = c || []
  } catch { /* 忽略 */ }
}
function assetLabel(id) {
  const a = assets.value.find(x => String(x.id) === String(id))
  return a ? `${a.assetNo} ${a.name}` : String(id || '-')
}

async function searchAsset() {
  if (!assetNoInput.value.trim()) { searchResults.value = []; return }
  try { searchResults.value = (await publicApi.search(assetNoInput.value.trim())).assets || [] } catch { searchResults.value = [] }
}
function selectAsset(a) {
  currentAsset.value = a
  applyForm.value = {
    assetId: a.id, assetNo: a.assetNo, assetName: a.name,
    brandModel: [a.brand, a.model].filter(Boolean).join(' '),
    categoryName: categories.value.find(c => c.id === a.categoryId)?.name || '-',
    status: a.status || '-', keeper: a.keeper || '-',
    scrapReason: applyForm.value.scrapReason, assetCondition: applyForm.value.assetCondition,
  }
  searchResults.value = []
}
async function submitApply() {
  if (!applyForm.value.assetId) { ElMessage.warning('请先搜索并选择资产'); return }
  if (!applyForm.value.scrapReason) { ElMessage.warning('请输入报废原因'); return }
  if (!applyForm.value.assetCondition) { ElMessage.warning('请选择设备状况'); return }
  try {
    await operationApi.applyScrap({
      assetId: applyForm.value.assetId, scrapReason: applyForm.value.scrapReason,
      assetCondition: applyForm.value.assetCondition,
      applicant: userStore.profile?.name || '', applyDate: new Date().toISOString().slice(0, 10),
    })
    ElMessage.success('报废申请已提交')
    applyForm.value = { assetId: null, assetNo: '', assetName: '', scrapReason: '', assetCondition: '' }
    currentAsset.value = null
    view.value = 'list'
    await loadApplications()
  } catch (e) { ElMessage.error(e.message || '提交失败') }
}

async function loadApplications() {
  try { applications.value = await operationApi.scrap({ status: listStatus.value === 'all' ? undefined : listStatus.value }) }
  catch { applications.value = [] }
}
const filteredApps = computed(() => listStatus.value === 'all' ? applications.value : applications.value)
function statusText(s) { return { pending: '待审批', approved: '已通过', rejected: '已拒绝', disposed: '已处置' }[s] || s || '-' }
function statusType(s) { return { pending: 'warning', approved: 'danger', rejected: 'info', disposed: 'info' }[s] || 'info' }
function methodLabel(v) { return disposalMethods.find(m => m.value === v)?.label || v || '-' }

function openReview(row, approved) {
  reviewForm.value = { id: row.id, approved, reviewer: userStore.profile?.name || '', reviewRemark: '', disposalMethod: 'recycle', disposalDate: '', disposalRemark: '' }
  reviewVisible.value = true
}
function openDispose(row) {
  disposeForm.value = { applicationId: row.id, disposalMethod: 'recycle', disposalDate: '', disposalRemark: '' }
  disposeVisible.value = true
}
async function submitReview() {
  try {
    await operationApi.reviewScrap(reviewForm.value)
    ElMessage.success('审批已提交'); reviewVisible.value = false; loadApplications()
  } catch (e) { ElMessage.error(e.message || '审批失败') }
}
async function submitDispose() {
  try {
    await operationApi.disposeScrap(disposeForm.value)
    ElMessage.success('处置已登记'); disposeVisible.value = false; loadApplications()
  } catch (e) { ElMessage.error(e.message || '登记失败') }
}
async function cancel(row) {
  await ElMessageBox.confirm('确认撤销该报废申请？', '提示', { type: 'warning' })
  try { await operationApi.cancelScrap(row.id); ElMessage.success('已撤销'); loadApplications() }
  catch (e) { ElMessage.error(e.message || '撤销失败') }
}
function reviewPage(row) { router.push(`/scrap/review/${row.id}`) }

onMounted(async () => {
  const preselected = route.query.asset_id
  await loadOptions()
  if (preselected) {
    const a = assets.value.find(x => String(x.id) === String(preselected))
    if (a) selectAsset(a)
  }
  if (view.value === 'list') loadApplications()
})
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <div class="am-toolbar">
        <div class="am-card-title">⚠️ 资产报废</div><div class="spacer"></div>
        <el-button @click="view = view === 'apply' ? 'list' : 'apply'">{{ view === 'apply' ? '报废申请列表' : '返回报废申请' }}</el-button>
      </div>

      <template v-if="view === 'apply'">
        <div class="am-alert">工具类资产可直接报废，无需审批；其他资产需提交申请，由管理员审批。</div>
        <el-form :model="applyForm" label-width="110px">
          <el-form-item label="输入资产编号搜索 *">
            <el-input v-model="assetNoInput" placeholder="输入资产编号" style="width: 300px" @keyup.enter="searchAsset" />
            <el-button @click="searchAsset">搜索</el-button>
            <div v-if="searchResults.length" class="search-dropdown">
              <div v-for="a in searchResults" :key="a.id" @click="selectAsset(a)">{{ a.assetNo }} {{ a.name }}（{{ a.status }}）</div>
            </div>
          </el-form-item>
          <template v-if="currentAsset">
            <div class="am-card-title">设备明细</div>
            <el-descriptions :column="2" border>
              <el-descriptions-item label="资产编号">{{ applyForm.assetNo }}</el-descriptions-item>
              <el-descriptions-item label="资产名称">{{ applyForm.assetName }}</el-descriptions-item>
              <el-descriptions-item label="品牌型号">{{ applyForm.brandModel || '-' }}</el-descriptions-item>
              <el-descriptions-item label="分类">{{ applyForm.categoryName }}</el-descriptions-item>
              <el-descriptions-item label="状态">{{ applyForm.status }}</el-descriptions-item>
              <el-descriptions-item label="使用人">{{ applyForm.keeper }}</el-descriptions-item>
            </el-descriptions>
            <el-form-item label="报废原因 *"><el-input v-model="applyForm.scrapReason" type="textarea" :rows="3" placeholder="请说明报废原因" /></el-form-item>
            <el-form-item label="设备状况 *">
              <el-select v-model="applyForm.assetCondition" style="width: 360px">
                <el-option v-for="c in conditions" :key="c" :label="c" :value="c" />
              </el-select>
            </el-form-item>
            <el-form-item><el-button v-perm="'asset_scrap'" type="primary" @click="submitApply">提交报废</el-button><el-button @click="router.push('/assets')">返回</el-button></el-form-item>
          </template>
        </el-form>
      </template>

      <template v-else>
        <div class="am-toolbar">
          <div class="am-card-title">📋 报废申请列表</div>
        </div>
        <div class="status-filter">
          <el-button v-for="s in [{v:'all',l:'全部'},{v:'pending',l:'待审批'},{v:'approved',l:'已通过'},{v:'rejected',l:'已拒绝'}]" :key="s.v"
                     :type="listStatus === s.v ? 'primary' : 'default'" size="small" @click="listStatus = s.v; loadApplications()">{{ s.l }}</el-button>
        </div>
        <el-table :data="filteredApps" stripe border>
          <el-table-column label="资产编号" min-width="120"><template #default="{ row }">{{ assetLabel(row.assetId) }}</template></el-table-column>
          <el-table-column label="资产名称" min-width="130"><template #default="{ row }">{{ assets.find(a => a.id === row.assetId)?.name || '-' }}</template></el-table-column>
          <el-table-column prop="applicant" label="申请人" width="100" />
          <el-table-column prop="applyDate" label="申请日期" width="110" />
          <el-table-column label="报废原因" min-width="160"><template #default="{ row }">{{ (row.scrapReason || '').slice(0, 20) }}{{ (row.scrapReason || '').length > 20 ? '...' : '' }}</template></el-table-column>
          <el-table-column label="状态" width="100"><template #default="{ row }"><el-tag :type="statusType(row.status)" effect="dark">{{ statusText(row.status) }}</el-tag></template></el-table-column>
          <el-table-column label="处置方式" width="120"><template #default="{ row }">{{ methodLabel(row.disposalMethod) }}</template></el-table-column>
          <el-table-column label="操作" width="200" fixed="right">
            <template #default="{ row }">
              <template v-if="row.status === 'pending'">
                <el-button link type="primary" @click="reviewPage(row)">审批</el-button>
                <el-button link type="warning" @click="cancel(row)">撤销</el-button>
              </template>
              <el-button v-else link type="info" @click="reviewPage(row)">查看</el-button>
              <el-button v-if="row.status === 'approved'" v-perm="'scrap_list'" link type="success" @click="openDispose(row)">处置</el-button>
            </template>
          </el-table-column>
        </el-table>
      </template>
    </div>

    <el-dialog v-model="reviewVisible" title="报废审批" width="560px">
      <el-form :model="reviewForm" label-width="100px">
        <el-form-item label="审核人"><el-input v-model="reviewForm.reviewer" /></el-form-item>
        <el-form-item label="审批意见 *"><el-input v-model="reviewForm.reviewRemark" type="textarea" :rows="2" placeholder="请输入审批意见" /></el-form-item>
        <template v-if="reviewForm.approved">
          <el-form-item label="处置方式"><el-select v-model="reviewForm.disposalMethod" style="width: 100%"><el-option v-for="m in disposalMethods" :key="m.value" :label="m.label" :value="m.value" /></el-select></el-form-item>
          <el-form-item label="处置日期"><el-date-picker v-model="reviewForm.disposalDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
        </template>
      </el-form>
      <template #footer><el-button @click="reviewVisible = false">取消</el-button><el-button type="primary" @click="submitReview">提交审批</el-button></template>
    </el-dialog>
    <el-dialog v-model="disposeVisible" title="处置登记" width="520px">
      <el-form :model="disposeForm" label-width="100px">
        <el-form-item label="处置方式 *"><el-select v-model="disposeForm.disposalMethod" style="width: 100%"><el-option v-for="m in disposalMethods" :key="m.value" :label="m.label" :value="m.value" /></el-select></el-form-item>
        <el-form-item label="处置日期"><el-date-picker v-model="disposeForm.disposalDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="disposeForm.disposalRemark" type="textarea" :rows="2" placeholder="可选" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="disposeVisible = false">取消</el-button><el-button type="primary" @click="submitDispose">确认处置</el-button></template>
    </el-dialog>
  </div>
</template>

<style scoped>
.search-dropdown, .status-filter { border-radius: 4px; }
.search-dropdown { border: 1px solid var(--am-line); max-height: 180px; overflow: auto; background: var(--am-card); }
.search-dropdown div { padding: 6px 10px; cursor: pointer; }
.search-dropdown div:hover { background: var(--am-bg-hover); }
.status-filter { display: flex; gap: 8px; margin-bottom: 12px; }
.am-alert { background: rgba(49,130,206,.08); border: 1px solid rgba(49,130,206,.3); padding: 10px 14px; border-radius: 4px; margin-bottom: 14px; }
</style>
