<script setup>
import { onMounted, ref } from 'vue'
import { publicApi } from '../api'
import { useUserStore } from '../store/user'

const userStore = useUserStore()
const keyword = ref('')
const persons = ref([])
const loading = ref(false)

async function search() {
  loading.value = true
  try {
    const data = await publicApi.search(keyword.value)
    persons.value = data.persons || []
  } catch { persons.value = [] } finally { loading.value = false }
}

function closeWindow() { window.close() }

function select(person) {
  if (window.opener && !window.opener.closed) {
    window.opener.postMessage({
      type: 'person_selected',
      name: person.name,
      jobNumber: person.jobNumber || '',
      orgName: person.orgName || '',
      dept: person.dept || '',
    }, '*')
    window.close()
  } else {
    userStore.setProfile({ lastPerson: person.name })
    window.close()
  }
}

onMounted(search)
</script>

<template>
  <div class="am-page">
    <div class="am-card">
      <div class="am-toolbar">
        <h3>选择员工</h3>
        <div class="spacer"></div>
        <el-button @click="closeWindow">关闭</el-button>
      </div>
      <div class="am-toolbar">
        <el-input v-model="keyword" placeholder="搜索姓名、工号、部门或职位" clearable style="width: 320px" @keyup.enter="search" />
        <el-button type="primary" @click="search">搜索</el-button>
      </div>
      <div v-if="loading" class="am-card"><el-skeleton :rows="4" animated /></div>
      <div v-else-if="!persons.length" class="am-empty">暂无人员</div>
      <div v-else class="person-list">
        <div v-for="p in persons" :key="p.id || p.name" class="person-card" @click="select(p)">
          <div class="person-name">{{ p.name }}</div>
          <div class="person-meta">{{ [p.orgName, p.dept, p.position].filter(Boolean).join(' | ') || p.jobNumber || '-' }}</div>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.person-list { display: grid; grid-template-columns: repeat(auto-fill, minmax(220px, 1fr)); gap: 10px; }
.person-card { border: 1px solid var(--am-line); border-radius: 6px; padding: 10px 14px; cursor: pointer; }
.person-card:hover { border-color: var(--am-brand); background: rgba(31,78,121,.05); }
.person-name { font-weight: 700; }
.person-meta { font-size: 12px; color: var(--am-muted); margin-top: 4px; }
</style>
