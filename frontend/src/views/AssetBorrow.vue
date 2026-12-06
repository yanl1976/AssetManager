<script setup>
import { ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { operationApi, publicApi } from '../api'

const assetNo = ref('')
const assets = ref([])
const selected = ref([])
const personKeyword = ref('')
const persons = ref([])
const form = ref({ toUser: '', borrowDate: '', remark: '' })

async function searchAsset() {
  try {
    const data = await publicApi.search(assetNo.value)
    assets.value = (data.assets || []).filter(a => a.status === '在库')
  } catch { assets.value = [] }
}

async function searchPerson() {
  try {
    const data = await publicApi.search(personKeyword.value)
    persons.value = data.persons || []
  } catch { persons.value = [] }
}

function add(row) {
  if (!selected.value.some(x => x.id === row.id)) selected.value.push({ ...row, quantity: 1 })
}

async function submit() {
  if (!selected.value.length) { ElMessage.warning('请先添加资产'); return }
  if (!form.value.toUser) { ElMessage.warning('请选择借用人'); return }
  await ElMessageBox.confirm(`确认借用 ${selected.value.length} 项资产？`, '提示', { type: 'warning' })
  let okCount = 0
  for (const row of selected.value) {
    try {
      await operationApi.borrow({ assetId: row.id, toUser: form.value.toUser, applyDate: form.value.borrowDate, remark: form.value.remark })
      okCount++
    } catch (error) { ElMessage.error(`${row.assetNo}：${error.message || '借用失败'}`) }
  }
  ElMessage.success(`完成 ${okCount} 项`)
  selected.value = []
  assetNo.value = ''
  assets.value = []
}
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <div class="am-toolbar">
        <el-input v-model="assetNo" placeholder="扫描或输入资产编号" style="width: 260px" @keyup.enter="searchAsset" />
        <el-button @click="searchAsset">搜索</el-button>
      </div>
      <el-table :data="assets" stripe border>
        <el-table-column prop="assetNo" label="资产编号" /><el-table-column prop="name" label="名称" />
        <el-table-column prop="model" label="型号" /><el-table-column prop="status" label="状态" />
        <el-table-column label="操作" width="80"><template #default="{ row }"><el-button link type="primary" @click="add(row)">添加</el-button></template></el-table-column>
      </el-table>
    </div>

    <div class="am-card">
      <div class="am-toolbar">
        <el-input v-model="personKeyword" placeholder="借用人姓名/工号" style="width: 240px" @keyup.enter="searchPerson" />
        <el-button @click="searchPerson">搜索</el-button>
        <el-select v-model="form.toUser" filterable placeholder="借用人" style="width: 200px">
          <el-option v-for="p in persons" :key="p.id" :label="p.name" :value="p.name" />
        </el-select>
        <el-date-picker v-model="form.borrowDate" type="date" value-format="YYYY-MM-DD" placeholder="借用日期" style="width: 180px" />
      </div>
      <el-input v-model="form.remark" placeholder="备注" />
      <el-table :data="selected" stripe border style="margin-top: 12px">
        <el-table-column prop="assetNo" label="资产编号" /><el-table-column prop="name" label="名称" />
        <el-table-column prop="model" label="型号" /><el-table-column prop="status" label="状态" />
        <el-table-column label="操作" width="80"><template #default="{ row }"><el-button link type="danger" @click="selected = selected.filter(x => x.id !== row.id)">移除</el-button></template></el-table-column>
      </el-table>
      <div class="am-toolbar" style="margin-top: 12px">
        <el-button @click="selected = []">清空列表</el-button>
        <div class="spacer"></div>
        <el-button v-perm="'asset_borrow'" type="primary" @click="submit">确认借用({{ selected.length }})</el-button>
      </div>
    </div>
  </div>
</template>
