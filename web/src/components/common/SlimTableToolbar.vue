<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { FullScreen, Operation, Refresh, Setting } from '@element-plus/icons-vue'

export type TableDensitySize = '' | 'small' | 'default' | 'large'

export interface TableColumnOption {
  key: string
  label: string
  /** 默认隐藏该列（用户仍可在列设置中勾选显示） */
  defaultHidden?: boolean
  /** 锁定必显，不允许隐藏 */
  locked?: boolean
}

const props = withDefaults(
  defineProps<{
    /** 表格尺寸（v-model:size） */
    size?: TableDensitySize
    /** 表格区域全屏状态（v-model:fullscreen） */
    fullscreen?: boolean
    /** 受控列清单（不传则隐藏列设置按钮） */
    columns?: TableColumnOption[]
    /** 持久化列显隐的 localStorage 键名 */
    storageKey?: string
    /** 是否显示刷新按钮 */
    showRefresh?: boolean
    /** 是否显示密度切换按钮 */
    showDensity?: boolean
    /** 是否显示列设置按钮 */
    showColumns?: boolean
    /** 是否显示区域全屏按钮 */
    showFullscreen?: boolean
    /** 外部加载中状态 */
    refreshing?: boolean
  }>(),
  {
    size: 'default',
    fullscreen: false,
    columns: () => [],
    storageKey: '',
    showRefresh: true,
    showDensity: true,
    showColumns: true,
    showFullscreen: true,
    refreshing: false
  }
)

const emit = defineEmits<{
  'update:size': [val: TableDensitySize]
  'update:fullscreen': [val: boolean]
  'update:visibleKeys': [keys: string[]]
  refresh: []
}>()

const DENSITY_OPTIONS: Array<{ value: TableDensitySize; label: string }> = [
  { value: 'small', label: '紧致' },
  { value: 'default', label: '标准' },
  { value: 'large', label: '宽松' }
]

const spinning = ref(false)
let spinTimer: number | null = null

const storageFullKey = computed(() => (props.storageKey ? `slim-table-cols:${props.storageKey}` : ''))

function computeDefaultVisibleKeys(): string[] {
  return props.columns.filter((c) => c.locked || !c.defaultHidden).map((c) => c.key)
}

function loadVisibleKeys(): string[] {
  const defaults = computeDefaultVisibleKeys()
  if (!storageFullKey.value || props.columns.length === 0) return defaults
  try {
    const raw = localStorage.getItem(storageFullKey.value)
    if (!raw) return defaults
    const saved = JSON.parse(raw) as unknown
    if (!Array.isArray(saved)) return defaults
    const validSet = new Set(props.columns.map((c) => c.key))
    const filtered = saved.filter((k): k is string => typeof k === 'string' && validSet.has(k))
    for (const c of props.columns) {
      if (c.locked && !filtered.includes(c.key)) {
        filtered.push(c.key)
      }
    }
    return filtered.length > 0 ? filtered : defaults
  } catch {
    return defaults
  }
}

const visibleKeys = ref<string[]>(loadVisibleKeys())

function persistVisibleKeys(keys: string[]) {
  if (!storageFullKey.value) return
  try {
    localStorage.setItem(storageFullKey.value, JSON.stringify(keys))
  } catch {
    // ignore storage quota errors
  }
}

watch(
  () => [props.columns, props.storageKey],
  () => {
    visibleKeys.value = loadVisibleKeys()
    emit('update:visibleKeys', [...visibleKeys.value])
  },
  { immediate: true }
)

const visibleKeySet = computed(() => new Set(visibleKeys.value))

const allChecked = computed(
  () => props.columns.length > 0 && visibleKeys.value.length === props.columns.length
)

const isIndeterminate = computed(
  () => visibleKeys.value.length > 0 && visibleKeys.value.length < props.columns.length
)

function updateVisibleKeys(next: string[]) {
  const lockedKeys = props.columns.filter((c) => c.locked).map((c) => c.key)
  const merged = Array.from(new Set([...lockedKeys, ...next]))
  visibleKeys.value = merged
  persistVisibleKeys(merged)
  emit('update:visibleKeys', [...merged])
}

function toggleAllColumns(checked: boolean) {
  if (checked) {
    updateVisibleKeys(props.columns.map((c) => c.key))
  } else {
    updateVisibleKeys(props.columns.filter((c) => c.locked).map((c) => c.key))
  }
}

function toggleColumn(key: string, checked: boolean) {
  const next = checked ? [...visibleKeys.value, key] : visibleKeys.value.filter((item) => item !== key)
  updateVisibleKeys(next)
}

function resetColumns() {
  if (storageFullKey.value) {
    try {
      localStorage.removeItem(storageFullKey.value)
    } catch {
      // ignore
    }
  }
  const defaults = computeDefaultVisibleKeys()
  visibleKeys.value = defaults
  emit('update:visibleKeys', [...defaults])
}

function isColVisible(key: string): boolean {
  if (!props.columns.length) return true
  return visibleKeySet.value.has(key)
}

function handleRefresh() {
  spinning.value = true
  emit('refresh')
  if (spinTimer !== null) window.clearTimeout(spinTimer)
  spinTimer = window.setTimeout(() => {
    spinning.value = false
    spinTimer = null
  }, 460)
}

function handleDensityCommand(cmd: string) {
  emit('update:size', cmd as TableDensitySize)
}

function toggleFullscreen() {
  emit('update:fullscreen', !props.fullscreen)
}

onBeforeUnmount(() => {
  if (spinTimer !== null) {
    window.clearTimeout(spinTimer)
    spinTimer = null
  }
})

defineExpose({
  visibleKeys,
  isColVisible,
  resetColumns
})
</script>

<template>
  <div class="slim-table-tools" role="toolbar" aria-label="表格工具栏">
    <!-- 刷新 -->
    <el-tooltip v-if="showRefresh" content="刷新数据" placement="top" :show-after="300">
      <button type="button" class="tool-btn" aria-label="刷新数据" @click="handleRefresh">
        <el-icon :class="{ 'is-spinning': spinning || refreshing }"><Refresh /></el-icon>
      </button>
    </el-tooltip>

    <!-- 表格密度 -->
    <el-dropdown v-if="showDensity" trigger="click" @command="handleDensityCommand">
      <span class="tool-trigger">
        <el-tooltip content="表格密度" placement="top" :show-after="300">
          <button type="button" class="tool-btn" aria-label="切换表格密度">
            <el-icon><Operation /></el-icon>
          </button>
        </el-tooltip>
      </span>
      <template #dropdown>
        <el-dropdown-menu>
          <el-dropdown-item
            v-for="opt in DENSITY_OPTIONS"
            :key="opt.value"
            :command="opt.value"
            :class="{ 'is-active-density': size === opt.value }"
          >
            {{ opt.label }}
          </el-dropdown-item>
        </el-dropdown-menu>
      </template>
    </el-dropdown>

    <!-- 列显隐设置 -->
    <el-popover v-if="showColumns && columns.length > 0" placement="bottom-end" :width="228" trigger="click">
      <template #reference>
        <span class="tool-trigger">
          <el-tooltip content="列显示设置" placement="top" :show-after="300">
            <button type="button" class="tool-btn" aria-label="列显示设置">
              <el-icon><Setting /></el-icon>
            </button>
          </el-tooltip>
        </span>
      </template>

      <div class="col-setting-pop">
        <div class="col-setting-head">
          <el-checkbox
            :model-value="allChecked"
            :indeterminate="isIndeterminate"
            @change="(v: unknown) => toggleAllColumns(Boolean(v))"
          >
            列展示
          </el-checkbox>
          <el-button link type="primary" size="small" @click="resetColumns">重置</el-button>
        </div>
        <div class="col-setting-list">
          <div v-for="col in columns" :key="col.key" class="col-setting-item">
            <el-checkbox
              :model-value="visibleKeySet.has(col.key)"
              :disabled="col.locked"
              @change="(v: unknown) => toggleColumn(col.key, Boolean(v))"
            >
              {{ col.label }}
            </el-checkbox>
          </div>
        </div>
      </div>
    </el-popover>

    <!-- 表格区域全屏 -->
    <el-tooltip
      v-if="showFullscreen"
      :content="fullscreen ? '退出全屏 (Esc)' : '表格全屏'"
      placement="top"
      :show-after="300"
    >
      <button
        type="button"
        class="tool-btn"
        :class="{ active: fullscreen }"
        :aria-label="fullscreen ? '退出全屏' : '表格全屏'"
        :aria-pressed="fullscreen"
        @click="toggleFullscreen"
      >
        <el-icon><FullScreen /></el-icon>
      </button>
    </el-tooltip>
  </div>
</template>

<style lang="scss" scoped>
.slim-table-tools {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.tool-trigger {
  display: inline-flex;
}

.tool-btn {
  @include flex-center($inline: true);
  width: 28px;
  height: 28px;
  padding: 0;
  border-radius: var(--slim-radius);
  border: 1px solid transparent;
  background: transparent;
  color: var(--slim-text-secondary);
  font-size: 15px;
  cursor: pointer;
  transition:
    background-color 0.14s ease,
    border-color 0.14s ease,
    color 0.14s ease;

  &:hover {
    background: var(--slim-bg-subtle);
    border-color: var(--slim-border);
    color: var(--slim-primary);
  }

  &.active {
    background: var(--slim-primary-soft);
    border-color: color-mix(in oklab, var(--slim-primary) 30%, var(--slim-border));
    color: var(--slim-primary);
  }

  &:focus-visible {
    outline: 2px solid var(--slim-primary);
    outline-offset: 1px;
  }
}

.is-spinning {
  @include motion-ok {
    animation: slimToolSpin 0.52s linear infinite;
  }
}

@keyframes slimToolSpin {
  to {
    transform: rotate(360deg);
  }
}

.col-setting-pop {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.col-setting-head {
  @include flex-between(8px);
  padding-bottom: 8px;
  border-bottom: 1px solid var(--slim-border);
}

.col-setting-list {
  max-height: 260px;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.col-setting-item {
  padding: 2px 4px;
  border-radius: 5px;
  transition: background-color 0.12s ease;

  &:hover {
    background: var(--slim-bg-subtle);
  }
}

:global(.el-dropdown-menu__item.is-active-density) {
  color: var(--slim-primary);
  font-weight: 600;
  background: var(--slim-primary-soft);
}
</style>
