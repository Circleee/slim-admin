<script setup lang="ts">
import { computed, getCurrentInstance, onBeforeUnmount, ref, useSlots, watch } from 'vue'
import SlimPagination from './SlimPagination.vue'
import SlimTableToolbar, { type TableColumnOption, type TableDensitySize } from './SlimTableToolbar.vue'

const props = withDefaults(
  defineProps<{
    title: string
    total?: number
    showPager?: boolean
    pageNum?: number
    pageSize?: number
    pageSizes?: number[]
    /** 是否撑满工作区可视高度，仅表格数据区内部滚动（表头/筛选栏/分页固定） */
    fillHeight?: boolean
    /** 显式开启右侧表格工具栏（若传入 columns 或绑定 @refresh 则自动开启） */
    showTools?: boolean
    /** 表格受控列配置（用于列显隐控制） */
    columns?: TableColumnOption[]
    /** 列显隐持久化 key */
    storageKey?: string
    /** 外部刷新加载态 */
    refreshing?: boolean
  }>(),
  {
    showPager: false,
    pageNum: 1,
    pageSize: 20,
    pageSizes: () => [10, 20, 50, 100],
    fillHeight: true,
    showTools: false,
    columns: () => [],
    storageKey: '',
    refreshing: false
  }
)

const emit = defineEmits<{
  (e: 'update:pageNum', val: number): void
  (e: 'update:pageSize', val: number): void
  (e: 'page-change'): void
  (e: 'refresh'): void
}>()

const slots = useSlots()
const instance = getCurrentInstance()

const tableSize = ref<TableDensitySize>('default')
const isFullscreen = ref(false)
const visibleKeys = ref<string[]>([])

const hasRefreshListener = computed(() => Boolean(instance?.vnode.props?.onRefresh))
const toolsEnabled = computed(() => props.showTools || props.columns.length > 0 || hasRefreshListener.value)

const visibleKeySet = computed(() => new Set(visibleKeys.value))

function isColVisible(key: string): boolean {
  if (!props.columns.length) return true
  if (visibleKeys.value.length === 0) {
    const col = props.columns.find((c) => c.key === key)
    return col ? Boolean(col.locked || !col.defaultHidden) : true
  }
  return visibleKeySet.value.has(key)
}

function handleEscExit(e: KeyboardEvent) {
  if (e.key === 'Escape' && isFullscreen.value) {
    isFullscreen.value = false
  }
}

watch(isFullscreen, (active) => {
  if (active) {
    window.addEventListener('keydown', handleEscExit)
  } else {
    window.removeEventListener('keydown', handleEscExit)
  }
})

onBeforeUnmount(() => {
  window.removeEventListener('keydown', handleEscExit)
})
</script>

<template>
  <div class="slim-page-stack" :class="{ 'is-fill': fillHeight }">
    <div v-if="slots.filter || slots.toolbar" class="slim-card slim-filter-bar">
      <div class="slim-filter-left">
        <slot name="filter" />
      </div>
      <div v-if="slots.toolbar" class="slim-toolbar-right">
        <slot name="toolbar" />
      </div>
    </div>

    <div class="slim-card slim-table-wrap" :class="{ 'is-fullscreen': isFullscreen }">
      <div class="slim-panel-head">
        <div class="slim-panel-head-left">
          <span class="slim-panel-bar" />
          <span class="slim-display-title slim-panel-title">{{ title }}</span>
          <slot name="header-extra" />
        </div>

        <div v-if="slots['header-right'] || toolsEnabled" class="slim-panel-head-right">
          <slot name="header-right" />
          <SlimTableToolbar
            v-if="toolsEnabled"
            v-model:size="tableSize"
            v-model:fullscreen="isFullscreen"
            :columns="columns"
            :storage-key="storageKey"
            :show-refresh="hasRefreshListener || showTools"
            :refreshing="refreshing"
            @refresh="emit('refresh')"
            @update:visible-keys="(keys) => (visibleKeys = keys)"
          />
        </div>
      </div>

      <div class="slim-table-body">
        <slot :table-size="tableSize" :is-col-visible="isColVisible" :is-fullscreen="isFullscreen" />
      </div>

      <div v-if="(showPager && typeof total === 'number') || slots['pager-extra']" class="slim-pager-bar">
        <SlimPagination
          v-if="showPager && typeof total === 'number'"
          :page-num="pageNum"
          :page-size="pageSize"
          :page-sizes="pageSizes"
          :total="total"
          @update:page-num="(v) => emit('update:pageNum', v)"
          @update:page-size="(v) => emit('update:pageSize', v)"
          @change="() => emit('page-change')"
        />
        <div v-if="slots['pager-extra']" class="slim-pager-extra">
          <slot name="pager-extra" />
        </div>
      </div>
    </div>

    <slot name="extra" />
  </div>
</template>

<style lang="scss" scoped>
.slim-page-stack {
  width: 100%;
  display: flex;
  flex-direction: column;
  gap: 12px;

  &.is-fill {
    height: 100%;
    min-height: 0;

    .slim-table-wrap {
      flex: 1;
      min-height: 0;
    }

    .slim-table-body {
      flex: 1;
      min-height: 0;
      overflow: hidden;
    }
  }
}

.slim-filter-bar {
  @include flex-between(10px);
  flex-shrink: 0;
  padding: 13px 18px;
  flex-wrap: wrap;
}

.slim-filter-left,
.slim-toolbar-right {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.slim-toolbar-right {
  margin-left: auto;
}

.slim-table-wrap {
  width: 100%;
  overflow: hidden;
  display: flex;
  flex-direction: column;

  &.is-fullscreen {
    position: fixed;
    inset: 0;
    z-index: 1500;
    width: 100vw;
    height: 100vh;
    height: 100dvh;
    border-radius: 0;
    border: none;
    background: var(--slim-bg-surface);

    .slim-table-body {
      flex: 1;
      min-height: 0;
      overflow: auto;
    }
  }
}

.slim-table-body {
  width: 100%;
}

.slim-panel-head {
  @include flex-between(12px);
  flex-shrink: 0;
  padding: 12px 18px;
  border-bottom: 1px solid var(--slim-border);

  &-left {
    display: flex;
    align-items: center;
    gap: 9px;
    min-width: 0;
  }

  &-right {
    display: flex;
    align-items: center;
    gap: 10px;
    flex-shrink: 0;
  }
}

.slim-panel-bar {
  @include title-accent-bar(14px);
}

.slim-panel-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--slim-text-primary);
}

.slim-panel-sub {
  padding: 2px 10px;
  border-radius: 99px;
  background: var(--slim-bg-subtle);
  border: 1px solid var(--slim-border);
  font-size: 12.5px;
  color: var(--slim-text-muted);
}

.slim-pager-bar {
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 10px;
  padding: 13px 18px;
  border-top: 1px solid var(--slim-border);
  background: color-mix(in oklab, var(--slim-bg-subtle) 45%, var(--slim-bg-surface));

  :deep(.slim-pagination-wrap) {
    flex: 1;
    min-width: 0;
  }
}

.slim-pager-extra {
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  gap: 6px;
}
</style>
