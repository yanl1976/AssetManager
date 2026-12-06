<script setup>
import { ref } from 'vue'
import { publicApi } from '../api'

const keyword = ref('')
const persons = ref([])
const selected = ref(null)
const assets = ref([])
const loading = ref(false)

async function search() {
  loading.value = true
  try {
    const data = await publicApi.search(keyword.value)
    persons.value = data.persons || []
  } catch { persons.value = [] } finally { loading.value = false }
}

async function select(person) {
  selected.value = person
  try { assets.value = await publicApi.personAssets(person.name) } catch { assets.value = [] }
}
function printCard() { window.print() }
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <h2>员工卡片 - 资产查询</h2>
      <div class="am-toolbar">
        <el-input v-model="keyword" placeholder="姓名 / 工号" clearable style="width: 260px" @keyup.enter="search" />
        <el-button type="primary" @click="search">查询</el-button>
      </div>
      <div v-if="loading" class="am-card"><el-skeleton :rows="4" animated /></div>
      <div v-else-if="!persons.length" class="am-empty">暂无人员</div>
      <el-table v-else :data="persons" stripe border>
        <el-table-column prop="name" label="姓名" />
        <el-table-column prop="jobNumber" label="工号" />
        <el-table-column prop="dept" label="部门" />
        <el-table-column prop="position" label="职位" />
        <el-table-column label="操作" width="90"><template #default="{ row }"><el-button link type="primary" @click="select(row)">查看卡片</el-button></template></el-table-column>
      </el-table>
    </div>

    <div v-if="selected" class="am-card">
      <div class="am-toolbar">
        <div class="am-card-title">{{ selected.name }} 的领用设备</div>
        <div class="spacer"></div>
        <el-button @click="printCard">打印卡片</el-button>
      </div>
      <div class="am-muted">组织：{{ selected.orgName || '-' }}　部门：{{ selected.dept || '-' }}　职位：{{ selected.position || '-' }}</div>
      <el-table :data="assets" stripe border style="margin-top: 12px">
        <el-table-column prop="assetNo" label="编号" />
        <el-table-column prop="name" label="名称" />
        <el-table-column prop="model" label="型号" />
        <el-table-column prop="quantity" label="数量" />
        <el-table-column prop="registerDate" label="领用时间" />
        <el-table-column prop="status" label="状态" />
      </el-table>
    </div>
  </div>
</template>
