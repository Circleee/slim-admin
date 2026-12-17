<script setup lang="ts">
import { computed, ref } from 'vue'

const ICON_LIST = [
  'Odometer',
  'House',
  'Monitor',
  'DataAnalysis',
  'DataBoard',
  'PieChart',
  'TrendCharts',
  'Setting',
  'Tools',
  'Operation',
  'Menu',
  'Grid',
  'List',
  'Collection',
  'Files',
  'Folder',
  'FolderOpened',
  'Document',
  'Tickets',
  'Memo',
  'Notebook',
  'Reading',
  'User',
  'UserFilled',
  'Avatar',
  'Postcard',
  'OfficeBuilding',
  'School',
  'Suitcase',
  'Key',
  'Lock',
  'Unlock',
  'Stamp',
  'Checked',
  'CircleCheck',
  'Warning',
  'Bell',
  'Message',
  'ChatDotRound',
  'Notification',
  'Promotion',
  'Position',
  'Compass',
  'Link',
  'Connection',
  'Share',
  'Upload',
  'Download',
  'Picture',
  'Camera',
  'Paperclip',
  'Search',
  'Filter',
  'Refresh',
  'Plus',
  'Edit',
  'Delete',
  'View',
  'Star',
  'Flag',
  'Calendar',
  'Clock',
  'Timer',
  'Location',
  'MapLocation',
  'Phone',
  'Printer',
  'Box',
  'Cpu',
  'Coin',
  'Wallet',
  'ShoppingBag',
  'Service',
  'Headset',
  'Guide',
  'MagicStick'
]

withDefaults(
  defineProps<{
    modelValue?: string
    placeholder?: string
    clearable?: boolean
  }>(),
  {
    modelValue: '',
    placeholder: '点击选择图标',
    clearable: true
  }
)

const emit = defineEmits<{
  (e: 'update:modelValue', val: string): void
}>()

const visible = ref(false)
const keyword = ref('')

const filteredIcons = computed(() => {
  const q = keyword.value.trim().toLowerCase()
  if (!q) return ICON_LIST
  return ICON_LIST.filter((name) => name.toLowerCase().includes(q))
})

function choose(name: string) {
  emit('update:modelValue', name)
  visible.value = false
}

function clearIcon() {
  emit('update:modelValue', '')
}
</script>

<template>
  <el-popover v-model:visible="visible" placement="bottom-start" :width="360" trigger="click">
    <template #reference>
      <el-input
        :model-value="modelValue"
        :placeholder="placeholder"
        readonly
        style="width: 100%; cursor: pointer"
      >
        <template #prefix>
          <el-icon v-if="modelValue"><component :is="modelValue" /></el-icon>
          <el-icon v-else><Grid /></el-icon>
        </template>
        <template v-if="clearable && modelValue" #suffix>
          <el-icon class="clear-btn" @click.stop="clearIcon"><CircleClose /></el-icon>
        </template>
      </el-input>
    </template>

    <div class="picker-panel">
      <el-input v-model="keyword" placeholder="筛选图标名称..." clearable />
      <div class="icon-grid">
        <button
          v-for="name in filteredIcons"
          :key="name"
          type="button"
          class="icon-cell"
          :class="{ active: modelValue === name }"
          :title="name"
          @click="choose(name)"
        >
          <el-icon :size="18"><component :is="name" /></el-icon>
          <span class="icon-name">{{ name }}</span>
        </button>
      </div>
    </div>
  </el-popover>
</template>

<style lang="scss" scoped>
.picker-panel {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.icon-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 6px;
  max-height: 240px;
  overflow-y: auto;
  padding-right: 2px;
}
.icon-cell {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 4px;
  padding: 8px 4px;
  border: 1px solid var(--slim-border);
  border-radius: var(--slim-radius);
  background: var(--slim-bg-subtle);
  color: var(--slim-text-primary);
  cursor: pointer;
  transition: all 0.12s;
}
.icon-cell:hover,
.icon-cell.active {
  border-color: var(--slim-primary);
  background: var(--slim-primary-soft);
  color: var(--slim-primary);
}
.icon-name {
  font-size: 11px;
  max-width: 70px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.clear-btn {
  cursor: pointer;
  color: var(--slim-text-muted);
}
.clear-btn:hover {
  color: var(--slim-text-primary);
}
</style>
