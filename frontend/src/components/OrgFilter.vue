<script setup>
import { onMounted, ref, watch } from 'vue'
import { genericApi } from '../api'

const props = defineProps({
  modelValue: { type: [String, Number], default: null },
  width: { type: String, default: '220px' },
})
const emit = defineEmits(['update:modelValue', 'change'])
const organizations = ref([])

async function load() {
  try {
    organizations.value = await genericApi.list('organizations') || []
  } catch {
    organizations.value = []
  }
}

function update(value) {
  emit('update:modelValue', value)
  emit('change', value)
}

watch(() => props.modelValue, () => {})
onMounted(load)
</script>

<template>
  <el-select :model-value="props.modelValue" filterable clearable placeholder="全部组织"
             :style="{ width }" @update:model-value="update">
    <el-option v-for="org in organizations" :key="org.id" :label="org.name" :value="org.id" />
  </el-select>
</template>
