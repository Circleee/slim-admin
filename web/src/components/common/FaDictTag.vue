<script setup lang="ts">
import { computed, onMounted } from 'vue'
import { useDictStore } from '@/stores/dict'

const props = defineProps<{
  dictType: string
  value?: string | number | null
}>()

const dictStore = useDictStore()

onMounted(() => {
  void dictStore.loadDict(props.dictType)
})

const item = computed(() => dictStore.getItem(props.dictType, props.value))
const tagType = computed(() => {
  const t = item.value?.tagType
  if (t === 'primary' || t === 'success' || t === 'warning' || t === 'danger' || t === 'info') {
    return t
  }
  return 'info'
})
</script>

<template>
  <el-tag :type="tagType" effect="light">
    {{ item ? item.dictLabel : (value ?? '-') }}
  </el-tag>
</template>
