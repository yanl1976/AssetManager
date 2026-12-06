<script setup>
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { authApi } from '../api'
import { useUserStore } from '../store/user'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()
const loading = ref(false)
const form = ref({ username: '', password: '' })

async function submit() {
  if (!form.value.username || !form.value.password) {
    ElMessage.warning('请输入用户名和密码')
    return
  }
  loading.value = true
  try {
    const data = await authApi.login(form.value)
    userStore.setLogin(data)
    router.push(route.query.redirect || '/dashboard')
  } catch (error) {
    ElMessage.error(error.message || '登录失败')
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="login-page">
    <div class="intro">
      <div class="brand"><span class="mark">▣</span>{{ userStore.systemName }}</div>
      <h1>资产全生命周期管理</h1>
      <p>台账 · 领用归还 · 维修 · 报废 · 库存 · 报表<br />统一权限与数据作用域，历史数据完整迁移。</p>
      <div class="hint">登录账号由系统管理员分配，生产环境禁止使用默认口令。</div>
    </div>
    <div class="login-panel">
      <div class="login-card">
        <h2>账号登录</h2>
        <el-form :model="form" label-position="top" @keyup.enter="submit">
          <el-form-item label="用户名"><el-input v-model="form.username" autocomplete="username" placeholder="请输入用户名" /></el-form-item>
          <el-form-item label="密码"><el-input v-model="form.password" type="password" show-password autocomplete="current-password" placeholder="请输入密码" /></el-form-item>
          <el-button type="primary" class="submit" :loading="loading" @click="submit">登 录</el-button>
        </el-form>
      </div>
    </div>
  </div>
</template>

<style scoped>
.login-page { display: flex; min-height: 100vh; background: #fff; }
.intro { flex: 1; background: linear-gradient(120deg, #0f2e5c 0%, #1e5eff 100%); color: #fff; padding: 90px 8vw; }
.brand { font-size: 18px; font-weight: 700; display: flex; align-items: center; gap: 10px; }
.mark { font-size: 26px; color: #9fc0ff; }
h1 { font-size: 38px; margin: 70px 0 18px; }
p { line-height: 2; opacity: .88; font-size: 16px; }
.hint { margin-top: 60px; font-size: 13px; opacity: .65; }
.login-panel { width: 430px; display: flex; align-items: center; justify-content: center; padding: 30px; }
.login-card { width: 100%; max-width: 320px; }
.login-card h2 { font-size: 24px; margin-bottom: 28px; }
.submit { width: 100%; height: 42px; }
@media (max-width: 860px) { .intro { display: none; } .login-panel { width: 100%; } }
</style>
