<script setup>
import { computed, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { systemApi } from '../api'
import { useUserStore } from '../store/user'

const isAdmin = computed(() => useUserStore().profile?.role === 'admin')
const password = ref('')
const items = ref([])
const options = [
  { label: '资产', value: 'assets' },
  { label: '变动记录', value: 'transactions' },
  { label: '维修记录', value: 'repairs' },
  { label: '报废申请', value: 'scrap' },
  { label: '以旧换新', value: 'exchange' },
  { label: '库存物资', value: 'stock' },
  { label: '出入库记录', value: 'stock_records' },
  { label: '人员', value: 'persons' },
  { label: '组织', value: 'organizations' },
  { label: '全部业务数据', value: 'all' },
]

async function submit() {
  if (!isAdmin.value) { ElMessage.error('仅管理员可执行初始化'); return }
  if (!password.value) { ElMessage.warning('请输入管理员密码'); return }
  if (!items.value.length) { ElMessage.warning('请选择初始化项目'); return }
  await ElMessageBox.confirm('此操作将清空所选业务数据（变动记录将作废保留，其余不可恢复），确认继续？', '危险操作', { type: 'warning' })
  try {
    const result = await systemApi.systemInit({ password: password.value, items: items.value })
    ElMessage.success(`已初始化：${(result.cleared || []).join('、')}`)
    password.value = ''
  } catch (error) { ElMessage.error(error.message || '初始化失败') }
}
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <div class="am-card-title">系统初始化</div>
      <div class="am-error">仅管理员可执行；必须输入当前管理员密码确认。</div>
      <div v-if="!isAdmin" class="am-error">当前账号非管理员，无法执行初始化。</div>
      <el-form label-width="120px" style="margin-top: 16px">
        <el-form-item label="管理员密码"><el-input v-model="password" type="password" show-password style="width: 320px" /></el-form-item>
        <el-form-item label="初始化项目">
          <el-checkbox-group v-model="items">
            <el-checkbox v-for="o in options" :key="o.value" :value="o.value">{{ o.label }}</el-checkbox>
          </el-checkbox-group>
        </el-form-item>
      </el-form>
      <el-button type="danger" @click="submit">执行初始化</el-button>
    </div>
  </div>
</template>
