<script setup>
import { computed, onMounted, ref, watch } from 'vue'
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

const topItems = [
  { path: '/assets', label: '资产台账', icon: '📦' },
  { path: '/persons-card', label: '员工卡片', icon: '🪪', popup: 'personCard' },
  { path: '/public-search', label: '设备检索', icon: '🔍', popup: 'equipSearch' },
  { path: '/assets/borrow', label: '资产借用', icon: '🤝' },
  { path: '/assets/return', label: '资产归还', icon: '↩️' },
  { path: '/approvals', label: '审批管理', icon: '✅' },
]
const bizItems = [
  { path: '/assets/scrap', label: '资产报废' },
  { path: '/repairs', label: '设备维修' },
  { path: '/tool/exchange', label: '工具以旧换新' },
  { path: '/stock/simple', label: '物资出入库' },
  { path: '/warehouse', label: '废旧物资' },
  { path: '/suppliers', label: '供应商管理' },
]
const reportItems = [
  { path: '/reports', label: '报表统计' },
  { path: '/dashboard', label: '仪表盘' },
]
const themeOptions = [
  { value: 'simple', label: '简', title: '简洁' },
  { value: 'business', label: '商', title: '商务' },
  { value: 'standard', label: '标', title: '标准' },
]
const openGroups = ref({ biz: false, report: false })

const activePath = computed(() => route.path)
const pageTitle = computed(() => route.meta.title || '资产管理系统')
const isAdmin = computed(() => userStore.profile?.role === 'admin')

function isActive(path) {
  return activePath.value === path || (path !== '/' && activePath.value.startsWith(path + '/'))
}
function isAnyActive(items) {
  return items.some(item => isActive(item.path))
}
watch(() => route.path, () => {
  if (isAnyActive(bizItems)) openGroups.value.biz = true
  if (isAnyActive(reportItems)) openGroups.value.report = true
}, { immediate: true })

function toggleGroup(key) {
  openGroups.value[key] = !openGroups.value[key]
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

function navigate(path, external, popup) {
  drawer.value = false
  if (popup) {
    const width = 800
    const height = 600
    const left = Math.max(0, (screen.width - width) / 2)
    const top = Math.max(0, (screen.height - height) / 2)
    window.open(path, popup, `width=${width},height=${height},scrollbars=yes,left=${left},top=${top}`)
  } else if (external) window.open(path, '_blank')
  else router.push(path)
}

function isThemeActive(value) {
  if (value === 'standard') return ['standard', 'default', 'dark'].includes(userStore.theme)
  return userStore.theme === value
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
      <div class="sidebar-head"><h5>🏢 资产管理系统</h5></div>
      <nav class="sidebar-nav">
        <div
          v-for="item in topItems"
          :key="item.path"
          class="nav-item"
          :class="{ active: isActive(item.path) }"
          @click="navigate(item.path, item.external, item.popup)"
        ><span class="nav-icon">{{ item.icon }}</span>{{ item.label }}</div>

        <div class="nav-item menu-toggle" :class="{ active: isAnyActive(bizItems) }" @click="toggleGroup('biz')">
          <span><span class="nav-icon">⚙️</span>业务管理</span>
          <span class="chevron" :class="{ open: openGroups.biz }">▾</span>
        </div>
        <div class="nav-submenu" :class="{ open: openGroups.biz }">
          <div
            v-for="item in bizItems"
            :key="item.path"
            class="nav-item submenu-item"
            :class="{ active: isActive(item.path) }"
            @click="navigate(item.path)"
          ><span class="submenu-arrow">›</span>{{ item.label }}</div>
        </div>

        <div class="nav-item menu-toggle" :class="{ active: isAnyActive(reportItems) }" @click="toggleGroup('report')">
          <span><span class="nav-icon">📊</span>报表统计</span>
          <span class="chevron" :class="{ open: openGroups.report }">▾</span>
        </div>
        <div class="nav-submenu" :class="{ open: openGroups.report }">
          <div
            v-for="item in reportItems"
            :key="item.path"
            class="nav-item submenu-item"
            :class="{ active: isActive(item.path) }"
            @click="navigate(item.path)"
          ><span class="submenu-arrow">›</span>{{ item.label }}</div>
        </div>

        <div v-if="isAdmin" class="nav-item" :class="{ active: isActive('/system') }" @click="navigate('/system')">
          <span class="nav-icon">⚙️</span>系统管理
        </div>
      </nav>
      <div class="sidebar-footer">
        <div class="theme-switch">
          <div class="theme-label">切换配色:</div>
          <div class="theme-buttons">
            <button v-for="t in themeOptions" :key="t.value"
                    :class="['theme-btn', { active: isThemeActive(t.value) }]"
                    :title="t.title" @click="switchTheme(t.value)">{{ t.label }}</button>
          </div>
        </div>
        <div class="nav-item logout-nav" @click="doLogout"><span class="nav-icon">🚪</span>退出登录</div>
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
        <div class="sidebar-head"><h5>🏢 资产管理系统</h5></div>
        <nav class="sidebar-nav">
          <div
            v-for="item in topItems"
            :key="item.path"
            class="nav-item"
            :class="{ active: isActive(item.path) }"
            @click="navigate(item.path, item.external, item.popup)"
          ><span class="nav-icon">{{ item.icon }}</span>{{ item.label }}</div>

          <div class="nav-item menu-toggle" :class="{ active: isAnyActive(bizItems) }" @click="toggleGroup('biz')">
            <span><span class="nav-icon">⚙️</span>业务管理</span>
            <span class="chevron" :class="{ open: openGroups.biz }">▾</span>
          </div>
          <div class="nav-submenu" :class="{ open: openGroups.biz }">
            <div
              v-for="item in bizItems"
              :key="item.path"
              class="nav-item submenu-item"
              :class="{ active: isActive(item.path) }"
              @click="navigate(item.path)"
            ><span class="submenu-arrow">›</span>{{ item.label }}</div>
          </div>

          <div class="nav-item menu-toggle" :class="{ active: isAnyActive(reportItems) }" @click="toggleGroup('report')">
            <span><span class="nav-icon">📊</span>报表统计</span>
            <span class="chevron" :class="{ open: openGroups.report }">▾</span>
          </div>
          <div class="nav-submenu" :class="{ open: openGroups.report }">
            <div
              v-for="item in reportItems"
              :key="item.path"
              class="nav-item submenu-item"
              :class="{ active: isActive(item.path) }"
              @click="navigate(item.path)"
            ><span class="submenu-arrow">›</span>{{ item.label }}</div>
          </div>

          <div v-if="isAdmin" class="nav-item" :class="{ active: isActive('/system') }" @click="navigate('/system')">
            <span class="nav-icon">⚙️</span>系统管理
          </div>
        </nav>
        <div class="sidebar-footer">
          <div class="theme-switch">
            <div class="theme-label">切换配色:</div>
            <div class="theme-buttons">
              <button v-for="t in themeOptions" :key="t.value"
                      :class="['theme-btn', { active: isThemeActive(t.value) }]"
                      :title="t.title" @click="switchTheme(t.value)">{{ t.label }}</button>
            </div>
          </div>
          <div class="nav-item logout-nav" @click="doLogout"><span class="nav-icon">🚪</span>退出登录</div>
        </div>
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
.sidebar {
  width: 220px;
  flex: 0 0 220px;
  background: var(--am-sidebar-bg);
  color: var(--am-sidebar-text);
  display: flex;
  flex-direction: column;
  overflow-y: auto;
  box-shadow: 2px 0 10px rgba(0,0,0,.08);
}
.sidebar-head {
  padding: 15px;
  text-align: center;
  border-bottom: 1px solid var(--am-sidebar-border);
}
.sidebar-head h5 { color: #fff; margin: 0; font-size: 16px; font-weight: 700; }
.sidebar-nav { flex: 1; padding: 4px 0; }
.nav-item {
  padding: 12px 20px;
  font-size: 14px;
  font-weight: 500;
  cursor: pointer;
  display: flex;
  align-items: center;
  border-left: 3px solid transparent;
  transition: all .3s;
}
.nav-item:hover { background: var(--am-sidebar-hover); border-left-color: var(--am-sidebar-active); }
.nav-item.active { background: var(--am-sidebar-hover); border-left-color: var(--am-sidebar-active); }
.nav-icon { display: inline-block; width: 20px; margin-right: 10px; text-align: center; }
.menu-toggle { justify-content: space-between; width: 100%; }
.chevron { font-size: 12px; transition: transform .3s; }
.chevron.open { transform: rotate(180deg); }
.nav-submenu { display: none; padding-left: 15px; }
.nav-submenu.open { display: block; }
.submenu-item { padding: 8px 15px 8px 25px; font-size: 14px; font-weight: 400; }
.submenu-arrow { display: inline-block; width: 18px; margin-right: 8px; opacity: .8; }
.sidebar-footer { border-top: 1px solid var(--am-sidebar-border); }
.theme-switch { padding: 12px 18px; }
.theme-label { font-size: 12px; opacity: .75; margin-bottom: 8px; }
.theme-buttons { display: flex; gap: 6px; }
.theme-btn {
  flex: 1;
  background: transparent;
  border: 1px solid rgba(255,255,255,.45);
  color: inherit;
  border-radius: 4px;
  padding: 4px 0;
  cursor: pointer;
}
html[data-theme='simple'] .theme-btn { border-color: rgba(0,0,0,.25); }
.theme-btn.active { background: var(--am-sidebar-active); border-color: var(--am-sidebar-active); color: #fff; }
.logout-nav { border-top: 1px solid var(--am-sidebar-border); border-left-width: 3px; }
.shell { flex: 1; min-width: 0; display: flex; flex-direction: column; }
.topbar { height: 56px; background: var(--am-card); border-bottom: 1px solid var(--am-line); display: flex; align-items: center; justify-content: space-between; padding: 0 20px; }
.top-left, .top-right { display: flex; align-items: center; gap: 12px; }
.crumb { color: var(--am-muted); font-size: 13px; }
.version { color: var(--am-muted); font-size: 12px; }
.user-chip { display: flex; align-items: center; gap: 8px; cursor: pointer; font-size: 13px; }
.avatar { width: 28px; height: 28px; border-radius: 50%; background: var(--am-brand); color: #fff; display: grid; place-items: center; }
.content { flex: 1; background: var(--am-bg); min-height: 0; }
.menu-button { display: none; }
.drawer-menu { background: var(--am-sidebar-bg); color: var(--am-sidebar-text); min-height: 100%; display: flex; flex-direction: column; }
@media (max-width: 860px) {
  .sidebar { display: none; }
  .menu-button { display: inline-flex; }
}
</style>
