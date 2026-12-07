<script setup>
import { computed } from 'vue'

defineOptions({ name: 'OrgTreeNode' })

const props = defineProps({
  node: { type: Object, required: true },
  expandedIds: { type: Set, required: true },
  selectedOrgId: { type: [Number, String], default: null },
  personCounts: { type: Object, default: () => ({}) },
  peopleByOrg: { type: Object, default: () => ({}) },
  depth: { type: Number, default: 0 },
})

const emit = defineEmits(['view', 'new-org', 'add-person', 'select-person', 'toggle'])

const children = computed(() => props.node.children || [])
const people = computed(() => props.peopleByOrg[props.node.id] || [])
const expandable = computed(() => children.value.length > 0 || people.value.length > 0)
const expanded = computed(() => props.expandedIds.has(props.node.id))
</script>

<template>
  <div class="org-node">
    <div class="org-row" :class="{ active: selectedOrgId === node.id }" @click="emit('view', node)">
      <span v-if="expandable" class="org-toggle" @click.stop="emit('toggle', node.id)">{{ expanded ? '▼' : '▶' }}</span>
      <span v-else class="org-toggle-placeholder"></span>
      <span>{{ depth === 0 ? '🏢' : '🏛️' }}</span>
      <span>{{ node.name }}</span>
      <span class="am-muted" style="margin-left:auto">{{ personCounts[node.id] || 0 }}人</span>
      <el-button link size="small" @click.stop="emit('new-org', node)">+组织</el-button>
      <el-button link size="small" @click.stop="emit('add-person', node)">+人员</el-button>
    </div>
    <div v-if="expanded" class="org-children">
      <OrgTreeNode
        v-for="child in children"
        :key="child.id"
        :node="child"
        :expanded-ids="expandedIds"
        :selected-org-id="selectedOrgId"
        :person-counts="personCounts"
        :people-by-org="peopleByOrg"
        :depth="depth + 1"
        @view="emit('view', $event)"
        @new-org="emit('new-org', $event)"
        @add-person="emit('add-person', $event)"
        @select-person="emit('select-person', $event)"
        @toggle="emit('toggle', $event)"
      />
      <div v-for="p in people" :key="p.id" class="person-row" @click="emit('select-person', p)">
        <span class="person-icon">👤</span>
        <span>{{ p.name }} ({{ p.jobNumber || '-' }})</span>
        <span class="am-muted" style="margin-left:auto">{{ p.position }}</span>
      </div>
      <el-button link size="small" class="add-person-btn" @click="emit('add-person', node)">+ 添加人员</el-button>
    </div>
  </div>
</template>

<style scoped>
.org-row { display:flex; align-items:center; gap:6px; padding:6px 8px; cursor:pointer; border-radius:4px; }
.org-row:hover { background:#f5f7fa; }
.org-row.active { background:#e3f2fd; }
.org-toggle { display:inline-flex; align-items:center; justify-content:center; width:18px; height:18px; color:#409eff; font-size:12px; user-select:none; }
.org-toggle-placeholder { width:18px; display:inline-block; }
.person-row { display:flex; align-items:center; gap:6px; padding:4px 8px; cursor:pointer; border-radius:4px; }
.person-row:hover { background:#f5f7fa; }
.org-children { margin-left: 22px; }
.person-icon { padding-left: 4px; }
.add-person-btn { margin-left: 22px; }
</style>
