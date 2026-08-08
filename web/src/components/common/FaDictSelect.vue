<script setup lang="ts">
import { computed, onMounted, watch } from 'vue'
import { useDictStore } from '@/stores/dict'

const props = withDefaults(
  defineProps<{
    modelValue?: string | string[]
    dictType: string
    mode?: 'select' | 'radio' | 'tree'
    placeholder?: string
    clearable?: boolean
    disabled?: boolean
    multiple?: boolean
    checkStrictly?: boolean
    width?: string
  }>(),
  {
    modelValue: '',
    mode: 'select',
    placeholder: '请选择',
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

const dictStore = useDictStore()

onMounted(() => {
  void dictStore.loadDict(props.dictType)
})

watch(
  () => props.dictType,
  (val) => {
    if (val) void dictStore.loadDict(val)
  }
)

const options = computed(() => dictStore.getItems(props.dictType))
const treeOptions = computed(() => dictStore.getTree(props.dictType))
const useTreeSelect = computed(
  () => props.mode === 'tree' || (props.mode === 'select' && dictStore.isTreeDict(props.dictType))
)

function onUpdate(val: string | string[] | undefined) {
  const normalized = val ?? (props.multiple ? [] : '')
  emit('update:modelValue', normalized)
  emit('change', normalized)
}
</script>

<template>
  <el-radio-group
    v-if="mode === 'radio'"
    :model-value="String(modelValue ?? '')"
    :disabled="disabled"
    @update:model-value="(v: string | number | boolean | undefined) => onUpdate(String(v ?? ''))"
  >
    <el-radio v-for="item in options" :key="item.dictValue" :value="item.dictValue">
      {{ item.dictLabel }}
    </el-radio>
  </el-radio-group>

  <el-tree-select
    v-else-if="useTreeSelect"
    :model-value="modelValue"
    :data="treeOptions"
    :props="{ label: 'dictLabel', value: 'dictValue', children: 'children' }"
    node-key="dictValue"
    :placeholder="placeholder"
    :clearable="clearable"
    :disabled="disabled"
    :multiple="multiple"
    :check-strictly="checkStrictly"
    filterable
    default-expand-all
    :style="{ width }"
    @update:model-value="onUpdate"
  />

  <el-select
    v-else
    :model-value="modelValue"
    :placeholder="placeholder"
    :clearable="clearable"
    :disabled="disabled"
    :multiple="multiple"
    :style="{ width }"
    @update:model-value="onUpdate"
  >
    <el-option
      v-for="item in options"
      :key="item.dictValue"
      :label="item.dictLabel"
      :value="item.dictValue"
    />
  </el-select>
</template>
