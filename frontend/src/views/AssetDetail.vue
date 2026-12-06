<script setup>
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { assetApi, operationApi } from '../api'

const route = useRoute()
const router = useRouter()
const asset = ref(null)
const transactions = ref([])
const repairs = ref([])

onMounted(async () => {
  try { asset.value = await assetApi.get(route.params.id) } catch { asset.value = null }
  try { transactions.value = await operationApi.transactions({ assetId: route.params.id }) } catch { transactions.value = [] }
  try { repairs.value = await operationApi.repairs({ assetId: route.params.id }) } catch { repairs.value = [] }
})
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <div class="am-toolbar"><el-button @click="router.push('/assets')">返回列表</el-button><div class="spacer"></div><el-button v-if="asset" type="primary" @click="router.push(`/assets/edit/${asset.id}`)">编辑</el-button></div>
      <div v-if="!asset" class="am-empty">资产不存在</div>
      <el-descriptions v-else :column="3" border>
        <el-descriptions-item label="资产编号">{{ asset.assetNo }}</el-descriptions-item>
        <el-descriptions-item label="名称">{{ asset.name }}</el-descriptions-item>
        <el-descriptions-item label="状态">{{ asset.status }}</el-descriptions-item>
        <el-descriptions-item label="品牌/型号">{{ asset.brand }} {{ asset.model }}</el-descriptions-item>
        <el-descriptions-item label="规格">{{ asset.spec }}</el-descriptions-item>
        <el-descriptions-item label="序列号">{{ asset.serialNo }}</el-descriptions-item>
        <el-descriptions-item label="原值">{{ asset.originalValue }}</el-descriptions-item>
        <el-descriptions-item label="净值">{{ asset.netValue }}</el-descriptions-item>
        <el-descriptions-item label="存放位置">{{ asset.location }}</el-descriptions-item>
        <el-descriptions-item label="保管人">{{ asset.keeper }}</el-descriptions-item>
        <el-descriptions-item label="部门">{{ asset.dept }}</el-descriptions-item>
        <el-descriptions-item label="备注">{{ asset.remark }}</el-descriptions-item>
      </el-descriptions>
    </div>
    <div class="am-card"><div class="am-card-title">变动记录</div><el-table :data="transactions" stripe border size="small"><el-table-column prop="transactionType" label="类型" /><el-table-column prop="fromStatus" label="原状态" /><el-table-column prop="toStatus" label="新状态" /><el-table-column prop="handler" label="经办人" /><el-table-column prop="applyDate" label="日期" /><el-table-column prop="remark" label="备注" /></el-table></div>
    <div class="am-card"><div class="am-card-title">维修记录</div><el-table :data="repairs" stripe border size="small"><el-table-column prop="repairType" label="类型" /><el-table-column prop="repairDate" label="送修日期" /><el-table-column prop="repairCost" label="费用" /><el-table-column prop="repairResult" label="结果" /><el-table-column prop="repairCompleteDate" label="完成日期" /></el-table></div>
  </div>
</template>
