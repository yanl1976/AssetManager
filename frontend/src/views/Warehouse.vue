<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { genericApi, operationApi } from '../api'

const tab = ref('已报废')
const keyword = ref('')
const categoryId = ref(null)
const page = ref(1)
const perPage = ref(20)
const allRows = ref([])
const applications = ref([])
const categories = ref([])
const orgs = ref([])
const loading = ref(false)
const disposeForm = ref({})
const disposeVisible = ref(false)
const disposalMethods = [{ label: '回收', value: 'recycle' }, { label: '丢弃', value: 'discard' }, { label: '变卖', value: 'sell' }]

async function load() {
  loading.value = true
  try {
    const [rows, apps, cats, orgList] = await Promise.all([
      operationApi.scrapWarehouse({ status: tab.value }),
      operationApi.scrap({ status: 'approved' }),
      genericApi.list('asset-categories').catch(() => []),
      genericApi.list('organizations').catch(() => []),
    ])
    allRows.value = rows || []
    applications.value = apps || []
    categories.value = cats || []
    orgs.value = orgList || []
    page.value = 1
  } catch { allRows.value = []; applications.value = [] } finally { loading.value = false }
}

const filtered = computed(() => {
  const kw = keyword.value?.trim()
  return allRows.value.filter(r => {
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
      <div class="am-toolbar">
        <el-input v-model="keyword" placeholder="资产编号 / 名称" clearable style="width: 220px" @keyup.enter="page = 1" />
        <el-select v-model="categoryId" placeholder="全部分类" clearable filterable style="width: 180px" @change="page = 1">
          <el-option v-for="c in categories" :key="c.id" :label="c.name" :value="c.id" />
        </el-select>
        <el-button @click="page = 1">查询</el-button>
        <div class="spacer"></div>
        <span class="am-muted">共 {{ filtered.length }} 条</span>
        <span>每页</span>
        <el-select v-model="perPage" style="width: 90px" @change="page = 1">
          <el-option :value="10" label="10" /><el-option :value="20" label="20" /><el-option :value="50" label="50" /><el-option :value="100" label="100" />
        </el-select>
      </div>
      <div v-if="loading" class="am-card"><el-skeleton :rows="5" animated /></div>
      <div v-else-if="!paged.length" class="am-empty">仓库暂无记录</div>
      <el-table v-else :data="paged" stripe border>
        <el-table-column type="index" label="序号" width="55" />
        <el-table-column prop="assetNo" label="编号" min-width="130" />
        <el-table-column prop="name" label="名称" min-width="150" />
        <el-table-column label="分类" min-width="110"><template #default="{ row }">{{ categoryName(row.categoryId) }}</template></el-table-column>
        <el-table-column label="组织" min-width="110"><template #default="{ row }">{{ orgName(row.orgId) }}</template></el-table-column>
        <el-table-column prop="originalValue" label="原值" width="110" />
        <el-table-column prop="purchaseDate" label="购置/报废日期" width="130" />
        <el-table-column prop="assetCondition" label="设备状况/磨损" width="120" />
        <el-table-column label="处置方式" width="100"><template #default="{ row }">{{ methodLabel(row.disposalMethod) }}</template></el-table-column>
        <el-table-column v-if="tab === '已报废'" label="操作" width="90" fixed="right"><template #default="{ row }"><el-button v-perm="'scrap_list'" link type="warning" @click="openDispose(row)">处置</el-button></template></el-table-column>
      </el-table>
      <div class="am-toolbar" style="margin-top: 12px" v-if="filtered.length">
        <div class="spacer"></div>
        <el-pagination layout="prev, pager, next" :total="filtered.length" :page-size="perPage" v-model:current-page="page" :page-count="totalPages" />
      </div>
    </div>

    <el-dialog v-model="disposeVisible" title="处置登记" width="520px">
      <el-form :model="disposeForm" label-width="100px">
        <el-form-item label="处置方式"><el-select v-model="disposeForm.disposalMethod" style="width: 100%"><el-option v-for="m in disposalMethods" :key="m.value" :label="m.label" :value="m.value" /></el-select></el-form-item>
        <el-form-item label="处置日期"><el-date-picker v-model="disposeForm.disposalDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="disposeForm.disposalRemark" type="textarea" :rows="2" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="disposeVisible = false">取消</el-button><el-button type="primary" @click="submitDispose">提交</el-button></template>
    </el-dialog>
  </div>
</template>
