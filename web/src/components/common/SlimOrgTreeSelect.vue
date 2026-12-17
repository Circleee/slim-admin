<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { fetchOrgTree, type OrgTreeNode } from '@/api/system'

const props = withDefaults(
  defineProps<{
    modelValue?: string | string[]
    placeholder?: string
    clearable?: boolean
    disabled?: boolean
    multiple?: boolean
    checkStrictly?: boolean
    width?: string
  }>(),
  {
    modelValue: '',
    placeholder: '请选择所属机构',
    clearable: true,
    disabled: false,
    multiple: false,
    checkStrictly: true,
    width: '100%'
  }
)

const emit = defineEmits<{
  (e: 'update:modelValue', val: string | string[]): void
  (e: 'change', val: string | string[]): void
}>()

const treeData = ref<OrgTreeNode[]>([])
const loading = ref(false)
let requestSeq = 0

async function loadTree() {
  const seq = ++requestSeq
  loading.value = true
  try {
    const tree = await fetchOrgTree()
    if (seq === requestSeq) treeData.value = tree
  } catch {
    if (seq === requestSeq) treeData.value = []
  } finally {
    if (seq === requestSeq) loading.value = false
  }
}

function onUpdate(val: string | string[] | undefined) {
  const normalized = val ?? (props.multiple ? [] : '')
  emit('update:modelValue', normalized)
  emit('change', normalized)
}

onMounted(loadTree)

defineExpose({ reload: loadTree })
</script>

<template>
  <el-tree-select
    :model-value="modelValue"
    :data="treeData"
    :loading="loading"
    :placeholder="placeholder"
    :clearable="clearable"
    :disabled="disabled"
    :multiple="multiple"
    :check-strictly="checkStrictly"
    :render-after-expand="false"
    default-expand-all
    node-key="id"
    :props="{ label: 'orgName', value: 'id', children: 'children' }"
    :style="{ width }"
    @update:model-value="onUpdate"
  />
</template>
