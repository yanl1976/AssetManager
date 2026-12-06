<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { publicApi } from '../api'

const router = useRouter()
const keyword = ref('')
const rows = ref([])
const loading = ref(false)
const searched = ref(false)

async function search() {
  loading.value = true
  searched.value = true
  try {
    const data = await publicApi.search(keyword.value)
    rows.value = data.assets || []
  } catch { rows.value = [] } finally { loading.value = false }
}

function clear() { keyword.value = ''; rows.value = []; searched.value = false }
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <h2>设备检索 - 输入资产编号查询</h2>
      <div class="am-toolbar">
        <el-input v-model="keyword" placeholder="资产编号 / 名称" clearable style="width: 320px" @keyup.enter="search" />
        <el-button type="primary" @click="search">搜索</el-button>
        <el-button @click="clear">清空</el-button>
      </div>
      <div v-if="loading" class="am-card"><el-skeleton :rows="4" animated /></div>
      <div v-else-if="searched && !rows.length" class="am-empty">未查询到设备</div>
      <el-table v-else-if="searched" :data="rows" stripe border>
        <el-table-column prop="assetNo" label="资产编号" />
        <el-table-column prop="name" label="资产名称" />
        <el-table-column prop="brand" label="品牌" />
        <el-table-column prop="model" label="型号" />
        <el-table-column prop="keeper" label="使用人" />
        <el-table-column prop="dept" label="部门" />
        <el-table-column prop="status" label="状态" />
        <el-table-column prop="categoryName" label="分类" />
        <el-table-column label="操作" width="90" fixed="right"><template #default="{ row }"><el-button link type="primary" @click="router.push(`/assets/view/${row.id}`)">详情</el-button></template></el-table-column>
      </el-table>
    </div>
  </div>
</template>
