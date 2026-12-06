<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { operationApi, publicApi } from '../api'

const router = useRouter()
const keyword = ref('')
const selected = ref(null)
const assets = ref([])
const personTx = ref([])
const loading = ref(false)
const message = ref('请输入员工姓名查询领用设备')
let searchTimer = null
let searchSeq = 0

function resetResult(tip) {
  selected.value = null
  assets.value = []
  personTx.value = []
  message.value = tip
}

function onInput() {
  if (searchTimer) clearTimeout(searchTimer)
  const kw = keyword.value.trim()
  if (!kw) {
    searchSeq += 1
    loading.value = false
    resetResult('请输入员工姓名查询领用设备')
    return
  }
  loading.value = true
  message.value = '正在查询...'
  searchTimer = setTimeout(doSearch, 300)
}

async function doSearch() {
  if (searchTimer) clearTimeout(searchTimer)
  const kw = keyword.value.trim()
  if (!kw) {
    searchSeq += 1
    loading.value = false
    resetResult('请输入员工姓名查询领用设备')
    return
  }
  const current = ++searchSeq
  loading.value = true
  message.value = '正在查询...'
  try {
    const data = await publicApi.search(kw)
    if (current !== searchSeq) return
    const person = (data.persons || [])[0]
    if (!person) {
      resetResult('未找到匹配的员工')
      return
    }
    selected.value = person
    const [assetResult, txResult] = await Promise.allSettled([
      publicApi.personAssets(person.name),
      operationApi.transactions({ keyword: person.name }),
    ])
    if (current !== searchSeq) return
    assets.value = assetResult.status === 'fulfilled' ? (assetResult.value || []) : []
    personTx.value = txResult.status === 'fulfilled' ? (txResult.value || []) : []
    message.value = assets.value.length ? '' : '该员工未领用资产'
  } catch {
    if (current === searchSeq) resetResult('查询失败，请重试')
  } finally {
    if (current === searchSeq) loading.value = false
  }
}

function goBack() {
  if (window.opener && !window.opener.closed) window.close()
  else router.push('/assets')
}

function modelOf(row) {
  return [row.brand, row.model, row.spec].filter(Boolean).join(' ') || '-'
}

const borrowDateMap = computed(() => {
  const map = {}
  const name = selected.value?.name || ''
  for (const tx of personTx.value) {
    const assetNo = tx.assetNo
    const date = tx.handleDate || tx.applyDate
    if (!assetNo || !date || !name) continue
    const incoming = ['借用', '领用', '转让', '维修领用'].includes(tx.transactionType)
      && String(tx.toUser || '').includes(name)
    if (!incoming) continue
    if (!map[assetNo] || date > map[assetNo]) map[assetNo] = date
  }
  return map
})

const assetRows = computed(() => assets.value.map((row, index) => ({
  ...row,
  index: index + 1,
  modelText: modelOf(row),
  borrowTime: borrowDateMap.value[row.assetNo] || row.registerDate || '-',
})))

function statusClass(status) {
  if (['在用', '已借出', '维修中'].includes(status)) return 'badge-success'
  if (status === '在库') return 'badge-info'
  if (['已报废', '已处置'].includes(status)) return 'badge-danger'
  return 'badge-secondary'
}

function personOf(tx) {
  const type = tx.transactionType
  if (['借用', '转让', '维修领用'].includes(type)) return tx.toUser || '-'
  return tx.fromUser || tx.toUser || '-'
}

function deptOf(tx) {
  const type = tx.transactionType
  return (['借用', '转让', '维修领用'].includes(type) ? tx.toDept : tx.fromDept) || '-'
}

onMounted(() => { document.title = '员工卡片 - 资产查询' })
onBeforeUnmount(() => { if (searchTimer) clearTimeout(searchTimer) })
</script>

<template>
  <div class="person-card-page">
    <header class="header">
      <div class="header-inner">
        <button class="back-link" @click="goBack"><span>←</span> 返回</button>
        <h4>👥 员工卡片</h4>
        <div class="header-spacer"></div>
      </div>
    </header>

    <section class="search-box">
      <div class="search-row">
        <input v-model="keyword" type="text" placeholder="请输入员工姓名" autofocus autocomplete="off"
               @input="onInput" @keyup.enter="doSearch" />
        <button class="search-btn" :disabled="loading" @click="doSearch">查询</button>
      </div>
    </section>

    <main class="result-area">
      <div v-if="loading" class="empty-tip"><p>正在查询...</p></div>
      <template v-else>
        <div v-if="selected" class="person-card">
          <h6>{{ selected.name }}</h6>
          <div>
            <span class="badge badge-secondary">{{ selected.orgName || '未分配组织' }}</span>
            <span class="badge badge-info">{{ selected.position || '无职位' }}</span>
            <span class="badge badge-primary">{{ selected.dept || '无部门' }}</span>
          </div>
        </div>

        <div v-if="selected && assetRows.length" class="asset-area">
          <h6 class="list-title">📋 领用设备清单 ({{ assetRows.length }}台)</h6>
          <div class="table-wrap">
            <table class="asset-table">
              <thead>
                <tr>
                  <th>序号</th>
                  <th>设备编号</th>
                  <th>设备名称</th>
                  <th>型号</th>
                  <th>数量</th>
                  <th>领用时间</th>
                  <th>状态</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="row in assetRows" :key="row.id || row.assetNo">
                  <td>{{ row.index }}</td>
                  <td><code>{{ row.assetNo }}</code></td>
                  <td>{{ row.name || '-' }}</td>
                  <td>{{ row.modelText }}</td>
                  <td>{{ row.quantity || 1 }}</td>
                  <td>{{ row.borrowTime }}</td>
                  <td><span class="status-badge" :class="statusClass(row.status)">{{ row.status || '-' }}</span></td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>

        <div v-if="selected && personTx.length" class="tx-area">
          <h6 class="list-title">📜 变动记录（含维修，{{ personTx.length }}条）</h6>
          <div class="table-wrap">
            <table class="asset-table tx-table">
              <thead>
                <tr>
                  <th>序号</th>
                  <th>日期</th>
                  <th>设备编号</th>
                  <th>设备名称</th>
                  <th>类型</th>
                  <th>相关人员</th>
                  <th>部门</th>
                  <th>状态</th>
                  <th>备注</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="(tx, index) in personTx" :key="tx.id || index">
                  <td>{{ index + 1 }}</td>
                  <td>{{ tx.handleDate || tx.applyDate || '-' }}</td>
                  <td>{{ tx.assetNo || '-' }}</td>
                  <td>{{ tx.assetName || '-' }}</td>
                  <td>{{ tx.transactionType || '-' }}</td>
                  <td>{{ personOf(tx) }}</td>
                  <td>{{ deptOf(tx) }}</td>
                  <td>{{ tx.toStatus || tx.fromStatus || '-' }}</td>
                  <td>{{ tx.remark || '-' }}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>

        <div v-if="message" class="empty-tip"><p>{{ message }}</p></div>
      </template>
    </main>

    <footer class="footer">资产管理系统 © 2026</footer>
  </div>
</template>

<style scoped>
.person-card-page { min-height: 100vh; background: #f5f5f5; }
.header { background: linear-gradient(135deg, #1a365d 0%, #2d4a7c 100%); color: #fff; padding: 20px; }
.header-inner { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
.header h4 { margin: 0; font-size: 20px; text-align: center; }
.header-spacer { width: 60px; }
.back-link { width: 60px; border: 0; background: transparent; color: #fff; font-size: 14px; cursor: pointer; padding: 0; text-align: left; }
.search-box { background: #fff; padding: 15px; box-shadow: 0 2px 4px rgba(0,0,0,.1); }
.search-row { display: flex; gap: 12px; }
.search-row input {
  flex: 1;
  min-width: 0;
  border: 2px solid #1a365d;
  border-radius: 25px;
  padding: 12px 20px;
  font-size: 16px;
  outline: none;
}
.search-row input:focus { box-shadow: 0 0 0 3px rgba(26,54,93,.12); }
.search-btn {
  width: 130px;
  border: 0;
  border-radius: 25px;
  background: #0d6efd;
  color: #fff;
  font-size: 16px;
  cursor: pointer;
}
.search-btn:disabled { opacity: .65; cursor: wait; }
.result-area { padding: 15px; }
.person-card {
  max-width: 1100px;
  background: #fff;
  border-radius: 10px;
  padding: 15px;
  margin-bottom: 15px;
  box-shadow: 0 2px 4px rgba(0,0,0,.1);
}
.person-card h6 { margin: 0 0 8px; color: #1a365d; font-weight: 700; font-size: 18px; }
.badge { display: inline-block; margin-right: 5px; padding: 6px 12px; border-radius: 15px; font-size: 12px; color: #fff; }
.badge-secondary { background: #6c757d; }
.badge-info { background: #0dcaf0; color: #0b4f5c; }
.badge-primary { background: #0d6efd; }
.asset-area, .tx-area { max-width: 1100px; margin-bottom: 15px; }
.list-title { margin: 0 0 8px; color: #495057; font-size: 15px; font-weight: 600; }
.table-wrap { overflow-x: auto; background: #fff; border-radius: 10px; }
.asset-table { width: 100%; border-collapse: collapse; font-size: 13px; background: #fff; border-radius: 10px; overflow: hidden; }
.asset-table th { background: #e9ecef; padding: 12px 8px; text-align: left; border: 1px solid #dee2e6; white-space: nowrap; font-weight: 600; color: #495057; }
.asset-table td { padding: 10px 8px; border: 1px solid #dee2e6; vertical-align: top; }
.asset-table tr:hover { background: #f8f9fa; }
.asset-table code { color: #d63384; }
.tx-table { font-size: 12px; }
.status-badge { padding: 3px 10px; border-radius: 10px; font-size: 11px; white-space: nowrap; }
.badge-success { background: #d4edda; color: #155724; }
.badge-danger { background: #f8d7da; color: #842029; }
.empty-tip { text-align: center; padding: 40px; color: #6c757d; }
.footer { text-align: center; padding: 20px; color: #6c757d; font-size: 12px; }
@media (max-width: 640px) {
  .header { padding: 16px; }
  .header h4 { font-size: 18px; }
  .search-row { flex-direction: column; }
  .search-btn { width: 100%; padding: 10px; }
}
</style>
