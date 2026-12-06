<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { authApi, organizationApi, systemApi } from '../api'
import { useUserStore } from '../store/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const drawer = ref(false)
const version = ref('')
const passwordVisible = ref(false)
const passwordForm = ref({ oldPassword: '', newPassword: '' })

const groups = [
  { title: '', items: [
    { path: '/assets', label: '资产台账' },
    { path: '/persons-card', label: '员工卡片' },
    { path: '/public-search', label: '设备检索', external: true },
    { path: '/assets/borrow', label: '资产借用' },
    { path: '/assets/return', label: '资产归还' },
    { path: '/approvals', label: '审批管理' },
  ] },
  { title: '业务管理', items: [
    { path: '/assets/scrap', label: '资产报废' },
    { path: '/repairs', label: '设备维修' },
    { path: '/tool/exchange', label: '工具以旧换新' },
    { path: '/stock/simple', label: '物资出入库' },
    { path: '/warehouse', label: '废旧物资' },
    { path: '/suppliers', label: '供应商管理' },
  ] },
  { title: '报表统计', items: [
    { path: '/reports', label: '报表统计' },
    { path: '/dashboard', label: '仪表盘' },
  ] },
  { title: '系统管理', admin: true, items: [
    { path: '/system', label: '系统管理' },
    { path: '/organizations', label: '组织架构' },
    { path: '/code-rules', label: '编码规则' },
    { path: '/users', label: '用户管理' },
    { path: '/logs', label: '操作日志' },
    { path: '/backup', label: '数据备份' },
    { path: '/transactions', label: '变动记录' },
    { path: '/system/init', label: '系统初始化' },
  ] },
]

const activePath = computed(() => route.path)
const pageTitle = computed(() => route.meta.title || '资产管理系统')
const visibleGroups = computed(() => groups.filter(g => !g.admin || userStore.profile?.role === 'admin'))

function isActive(path) {
  return activePath.value === path || (path !== '/' && activePath.value.startsWith(path + '/'))
}

onMounted(async () => {
  try {
    const [info, ver, scope, settings] = await Promise.all([
      systemApi.info(), systemApi.version(), organizationApi.scope(), systemApi.settings(),
    ])
    userStore.setSystemName(info.systemName)
    userStore.setScope(scope)
    const values = Object.fromEntries((settings || []).map(s => [s.settingKey, s.settingValue]))
    if (values.theme) userStore.setTheme(values.theme)
    if (values.page_size) userStore.setPageSize(values.page_size)
    version.value = ver.version
  } catch {
    // 接口异常已在请求层提示，不阻断页面
  }
})

function navigate(path, external) {
  drawer.value = false
  if (external) window.open(path, '_blank')
  else router.push(path)
}

async function switchTheme(theme) {
  userStore.setTheme(theme)
  if (userStore.profile?.role === 'admin') {
    try { await systemApi.saveSetting({ settingKey: 'theme', settingValue: theme }) } catch { /* 本地已生效 */ }
  }
}

async function submitPassword() {
  try {
    await authApi.changePassword(passwordForm.value)
    ElMessage.success('密码已修改')
    passwordVisible.value = false
    passwordForm.value = { oldPassword: '', newPassword: '' }
  } catch (error) {
    ElMessage.error(error.message || '修改失败')
  }
}

async function doLogout() {
  await ElMessageBox.confirm('确认退出登录？', '提示', { type: 'warning' })
  userStore.logout()
  router.push('/login')
}
</script>

<template>
  <div class="layout">
    <aside class="sidebar">
      <div class="logo"><span class="logo-mark">▣</span><span>{{ userStore.systemName }}</span></div>
      <nav v-for="group in visibleGroups" :key="group.title" class="nav-group">
        <div v-if="group.title" class="nav-title">{{ group.title }}</div>
        <div
          v-for="item in group.items"
          :key="item.path"
          class="nav-item"
          :class="{ active: isActive(item.path) }"
          @click="navigate(item.path, item.external)"
        >{{ item.label }}</div>
      </nav>
      <div class="theme-switch">
        <div class="theme-label">切换配色</div>
        <div class="theme-buttons">
          <button v-for="t in [{v:'simple',l:'简'},{v:'business',l:'商'},{v:'standard',l:'标'},{v:'dark',l:'深'}]" :key="t.v"
                  :class="['theme-btn', { active: userStore.theme === t.v }]" @click="switchTheme(t.v)">{{ t.l }}</button>
        </div>
      </div>
    </aside>

    <div class="shell">
      <header class="topbar">
        <div class="top-left">
          <el-button class="menu-button" text @click="drawer = true">菜单</el-button>
          <span class="crumb">工作台 / {{ pageTitle }}</span>
        </div>
        <div class="top-right">
          <span class="version">v{{ version }}</span>
          <span class="version">数据域：{{ userStore.scope.admin ? '全域' : `${(userStore.scope.orgIds || []).length} 个组织` }}</span>
          <el-dropdown trigger="click">
            <span class="user-chip"><span class="avatar">{{ (userStore.profile.name || '用').slice(0, 1) }}</span>{{ userStore.profile.name || '用户' }}</span>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item @click="passwordVisible = true">修改密码</el-dropdown-item>
                <el-dropdown-item @click="doLogout">退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </header>
      <main class="content"><router-view /></main>
    </div>

    <el-drawer v-model="drawer" direction="ltr" size="240px" :with-header="false">
      <div class="drawer-menu">
        <div class="logo"><span class="logo-mark">▣</span><span>{{ userStore.systemName }}</span></div>
        <nav v-for="group in visibleGroups" :key="group.title" class="nav-group">
          <div v-if="group.title" class="nav-title">{{ group.title }}</div>
          <div v-for="item in group.items" :key="item.path" class="nav-item" :class="{ active: isActive(item.path) }" @click="navigate(item.path, item.external)">{{ item.label }}</div>
        </nav>
      </div>
    </el-drawer>

    <el-dialog v-model="passwordVisible" title="修改密码" width="420px">
      <el-form :model="passwordForm" label-width="90px">
        <el-form-item label="原密码"><el-input v-model="passwordForm.oldPassword" type="password" show-password /></el-form-item>
        <el-form-item label="新密码"><el-input v-model="passwordForm.newPassword" type="password" show-password /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="passwordVisible = false">取消</el-button>
        <el-button type="primary" @click="submitPassword">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.layout { display: flex; min-height: 100vh; }
.sidebar { width: 220px; flex: 0 0 220px; background: var(--am-navy); color: #c9d8f0; padding: 16px 0; }
.logo { display: flex; align-items: center; gap: 8px; padding: 0 18px 18px; color: #fff; font-weight: 700; font-size: 16px; border-bottom: 1px solid rgba(255,255,255,.12); margin-bottom: 10px; }
.logo-mark { color: #9fc0ff; font-size: 20px; }
.nav-title { padding: 12px 18px 5px; font-size: 11px; letter-spacing: 1px; opacity: .55; }
.nav-item { padding: 9px 18px; font-size: 14px; cursor: pointer; border-left: 3px solid transparent; }
.nav-item:hover { background: rgba(255,255,255,.08); }
.nav-item.active { background: var(--am-brand); color: #fff; border-left-color: #9fc0ff; }
.theme-switch { margin-top: 16px; padding: 12px 18px; border-top: 1px solid rgba(255,255,255,.12); }
.theme-label { font-size: 11px; opacity: .55; margin-bottom: 8px; }
.theme-buttons { display: flex; gap: 6px; }
.theme-btn { flex: 1; background: transparent; border: 1px solid rgba(255,255,255,.3); color: #c9d8f0; border-radius: 4px; padding: 4px 0; cursor: pointer; }
.theme-btn.active { background: var(--am-brand); border-color: var(--am-brand); color: #fff; }
.shell { flex: 1; min-width: 0; display: flex; flex-direction: column; }
.topbar { height: 56px; background: #fff; border-bottom: 1px solid var(--am-line); display: flex; align-items: center; justify-content: space-between; padding: 0 20px; }
.top-left, .top-right { display: flex; align-items: center; gap: 12px; }
.crumb { color: var(--am-muted); font-size: 13px; }
.version { color: var(--am-muted); font-size: 12px; }
.user-chip { display: flex; align-items: center; gap: 8px; cursor: pointer; font-size: 13px; }
.avatar { width: 28px; height: 28px; border-radius: 50%; background: var(--am-brand); color: #fff; display: grid; place-items: center; }
.content { flex: 1; background: var(--am-bg); min-height: 0; }
.menu-button { display: none; }
.drawer-menu { background: var(--am-navy); color: #c9d8f0; min-height: 100%; padding: 16px 0; }
@media (max-width: 860px) {
  .sidebar { display: none; }
  .menu-button { display: inline-flex; }
}
</style>
