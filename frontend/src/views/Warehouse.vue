<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { genericApi, operationApi } from '../api'

const tab = ref('scrap')
const keyword = ref('')
const categoryId = ref(null)
const page = ref(1)
const perPage = ref(20)
const scrapRows = ref([])
const disposedRows = ref([])
const abandonedRows = ref([])
const applications = ref([])
const categories = ref([])
const orgs = ref([])
const loading = ref(false)
const disposeVisible = ref(false)
const disposeForm = ref({})
const disposalMethods = [{ label: '♻️ 回收', value: 'recycle' }, { label: '🗑️ 丢弃', value: 'discard' }, { label: '💰 变卖', value: 'sell' }]

async function load() {
  loading.value = true
  try {
    const [scrap, disposed, abandoned, apps, cats, orgList] = await Promise.all([
      operationApi.scrapWarehouse({ status: '已报废' }),
      operationApi.scrapWarehouse({ status: '已处置' }),
      operationApi.scrapWarehouse({ status: '已废弃' }),
      operationApi.scrap({ status: 'approved' }),
      genericApi.list('asset-categories').catch(() => []),
      genericApi.list('organizations').catch(() => []),
    ])
    scrapRows.value = scrap || []
    disposedRows.value = disposed || []
    abandonedRows.value = abandoned || []
    applications.value = apps || []
    categories.value = cats || []
    orgs.value = orgList || []
    page.value = 1
  } catch { scrapRows.value = []; disposedRows.value = []; abandonedRows.value = [] } finally { loading.value = false }
}

const currentRows = computed(() => tab.value === 'scrap' ? scrapRows.value : tab.value === 'disposed' ? disposedRows.value : abandonedRows.value)
const filtered = computed(() => {
  const kw = keyword.value?.trim()
  return currentRows.value.filter(r => {
    if (kw && !((r.assetNo || '').includes(kw) || (r.name || '').includes(kw))) return false
    if (categoryId.value && String(r.categoryId) !== String(categoryId.value)) return false
    return true
  })
})
const paged = computed(() => filtered.value.slice((page.value - 1) * perPage.value, page.value * perPage.value))
const totalPages = computed(() => Math.max(1, Math.ceil(filtered.value.length / perPage.value)))

function categoryName(id) { return categories.value.find(c => String(c.id) === String(id))?.name || '-' }
function orgName(id) { return orgs.value.find(o => String(o.id) === String(id))?.name || '-' }
function methodLabel(v) { return disposalMethods.find(m => m.value === v)?.label || v || '-' }

function openDispose(row) {
  const app = applications.value.find(a => String(a.assetId) === String(row.id))
  if (!app) { ElMessage.warning('未找到对应的已批准报废申请'); return }
  disposeForm.value = { applicationId: app.id, disposalMethod: 'recycle', disposalDate: '', disposalRemark: '' }
  disposeVisible.value = true
}
async function submitDispose() {
  try {
    await operationApi.disposeScrap(disposeForm.value)
    ElMessage.success('处置已登记'); disposeVisible.value = false; load()
  } catch (e) { ElMessage.error(e.message || '处置失败') }
}
function switchTab(t) { tab.value = t; page.value = 1 }

onMounted(load)
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <div class="am-toolbar"><div class="am-card-title">🗑️ 废旧物资</div><div class="spacer"></div><span class="am-muted">报废 {{ scrapRows.length }} / 已处置 {{ disposedRows.length }} / 废弃 {{ abandonedRows.length }}</span></div>
      <div class="main-tabs">
        <el-button v-for="t in [{v:'scrap',l:'📋 报废物资'},{v:'disposed',l:'✅ 已处置'},{v:'abandoned',l:'🔧 废弃物资'}]" :key="t.v"
                   :type="tab === t.v ? 'primary' : 'default'" @click="switchTab(t.v)">{{ t.l }}</el-button>
      </div>
      <div class="am-toolbar" v-if="tab === 'abandoned'">
        <el-input v-model="keyword" placeholder="搜索资产编号/名称..." clearable style="width: 240px" @keyup.enter="page = 1" />
        <el-select v-model="categoryId" placeholder="全部分类" clearable style="width: 180px" @change="page = 1"><el-option v-for="c in categories" :key="c.id" :label="c.name" :value="c.id" /></el-select>
        <el-button @click="page = 1">搜索</el-button>
        <div class="spacer"></div>
        <span class="am-muted">共 {{ filtered.length }} 条</span>
        <span>每页</span>
        <el-select v-model="perPage" style="width: 90px" @change="page = 1"><el-option :value="10" label="10" /><el-option :value="20" label="20" /><el-option :value="50" label="50" /><el-option :value="100" label="100" /></el-select>
      </div>
      <div v-if="loading" class="am-card"><el-skeleton :rows="5" animated /></div>
      <div v-else-if="!paged.length" class="am-empty">仓库暂无记录</div>

      <el-table v-else-if="tab === 'scrap'" :data="paged" stripe border>
        <el-table-column type="index" label="序号" width="60" />
        <el-table-column prop="assetNo" label="资产编号" /><el-table-column prop="name" label="资产名称" />
        <el-table-column label="分类"><template #default="{ row }">{{ categoryName(row.categoryId) }}</template></el-table-column>
        <el-table-column label="组织"><template #default="{ row }">{{ orgName(row.orgId) }}</template></el-table-column>
        <el-table-column prop="originalValue" label="原值" /><el-table-column prop="purchaseDate" label="报废日期" />
        <el-table-column prop="assetCondition" label="设备状况" /><el-table-column label="处置方式"><template #default="{ row }">{{ methodLabel(row.disposalMethod) }}</template></el-table-column>
        <el-table-column label="操作" width="90"><template #default="{ row }"><el-button v-perm="'scrap_list'" link type="warning" @click="openDispose(row)">处置</el-button></template></el-table-column>
      </el-table>

      <el-table v-else-if="tab === 'disposed'" :data="paged" stripe border>
        <el-table-column type="index" label="序号" width="60" />
        <el-table-column prop="assetNo" label="资产编号" /><el-table-column prop="name" label="资产名称" />
        <el-table-column label="分类"><template #default="{ row }">{{ categoryName(row.categoryId) }}</template></el-table-column>
        <el-table-column prop="purchaseDate" label="购置日期" /><el-table-column prop="originalValue" label="原值" /><el-table-column prop="netValue" label="净值" />
        <el-table-column label="处置方式"><template #default="{ row }">{{ methodLabel(row.disposalMethod) }}</template></el-table-column>
        <el-table-column prop="disposalDate" label="处置日期" />
      </el-table>

      <el-table v-else :data="paged" stripe border>
        <el-table-column type="index" label="序号" width="60" />
        <el-table-column prop="assetNo" label="资产编号" /><el-table-column prop="name" label="资产名称" />
        <el-table-column label="分类"><template #default="{ row }">{{ categoryName(row.categoryId) }}</template></el-table-column>
        <el-table-column label="组织"><template #default="{ row }">{{ orgName(row.orgId) }}</template></el-table-column>
        <el-table-column prop="originalValue" label="原值" /><el-table-column prop="disposalDate" label="废弃日期" />
        <el-table-column prop="wearLevel" label="磨损等级" /><el-table-column prop="replacement" label="换新物资" />
      </el-table>

      <div class="am-toolbar" v-if="filtered.length" style="margin-top: 12px">
        <div class="spacer"></div>
        <el-pagination v-model:current-page="page" :total="filtered.length" :page-size="perPage" :page-count="totalPages" layout="prev, pager, next" />
      </div>
    </div>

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
.main-tabs { display: flex; gap: 8px; margin-bottom: 14px; }
</style>
