<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useTabsStore, type TabRecord } from '@/stores/tabs'

const route = useRoute()
const router = useRouter()
const tabsStore = useTabsStore()

const contextMenu = reactive({
  visible: false,
  x: 0,
  y: 0,
  targetPath: ''
})

function getCapabilities(targetPath: string) {
  const list = tabsStore.tabs
  const idx = list.findIndex((t) => t.path === targetPath)
  const target = idx >= 0 ? list[idx] : undefined
  return {
    canCloseCurrent: Boolean(target && !target.affix),
    canCloseLeft: idx > 0 && list.slice(0, idx).some((t) => !t.affix),
    canCloseRight: idx >= 0 && list.slice(idx + 1).some((t) => !t.affix),
    canCloseOthers: list.some((t) => t.path !== targetPath && !t.affix),
    canCloseAll: list.some((t) => !t.affix)
  }
}

const ctxCaps = computed(() => getCapabilities(contextMenu.targetPath || route.fullPath))

function closeTab(path: string) {
  const nextPath = tabsStore.removeTab(path)
  if (nextPath && route.fullPath === path) {
    router.push(nextPath)
  }
}

async function runAction(action: string, targetPath: string) {
  hideContextMenu()
  if (action === 'refresh') {
    if (route.fullPath !== targetPath) {
      await router.push(targetPath)
    }
    tabsStore.triggerRefresh(targetPath)
    return
  }
  if (action === 'closeCurrent') {
    closeTab(targetPath)
    return
  }
  if (action === 'closeLeft') {
    tabsStore.closeLeft(targetPath)
    if (!tabsStore.hasPath(route.fullPath)) {
      router.push(targetPath)
    }
    return
  }
  if (action === 'closeRight') {
    tabsStore.closeRight(targetPath)
    if (!tabsStore.hasPath(route.fullPath)) {
      router.push(targetPath)
    }
    return
  }
  if (action === 'closeOthers') {
    tabsStore.closeOthers(targetPath)
    if (route.fullPath !== targetPath) {
      router.push(targetPath)
    }
    return
  }
  if (action === 'closeAll') {
    const homePath = tabsStore.closeAll()
    if (route.fullPath !== homePath) {
      router.push(homePath)
    }
  }
}

function openContextMenu(e: MouseEvent, tab: TabRecord) {
  const menuWidth = 148
  const menuHeight = 236
  contextMenu.x = Math.max(8, Math.min(e.clientX, window.innerWidth - menuWidth - 8))
  contextMenu.y = Math.max(8, Math.min(e.clientY, window.innerHeight - menuHeight - 8))
  contextMenu.targetPath = tab.path
  contextMenu.visible = true
}

function toggleTabMenu(e: MouseEvent, tab: TabRecord) {
  if (contextMenu.visible && contextMenu.targetPath === tab.path) {
    hideContextMenu()
    return
  }
  const el = e.currentTarget as HTMLElement | null
  const rect = el?.getBoundingClientRect()
  const menuWidth = 148
  const menuHeight = 236
  if (rect) {
    contextMenu.x = Math.max(8, Math.min(rect.left, window.innerWidth - menuWidth - 8))
    contextMenu.y = Math.max(8, Math.min(rect.bottom + 6, window.innerHeight - menuHeight - 8))
  } else {
    contextMenu.x = Math.max(8, Math.min(e.clientX, window.innerWidth - menuWidth - 8))
    contextMenu.y = Math.max(8, Math.min(e.clientY, window.innerHeight - menuHeight - 8))
  }
  contextMenu.targetPath = tab.path
  contextMenu.visible = true
}

function hideContextMenu() {
  contextMenu.visible = false
}

function handleKeydown(e: KeyboardEvent) {
  if (e.key === 'Escape') hideContextMenu()
}

onMounted(() => {
  window.addEventListener('click', hideContextMenu)
  window.addEventListener('keydown', handleKeydown)
})

onBeforeUnmount(() => {
  window.removeEventListener('click', hideContextMenu)
  window.removeEventListener('keydown', handleKeydown)
})
</script>

<template>
  <div class="tabs-bar slim-glass-chrome">
    <div class="tabs-scroll">
      <div
        v-for="tab in tabsStore.tabs"
        :key="tab.path"
        class="tab-chip"
        :class="{
          active: route.fullPath === tab.path,
          'menu-open': contextMenu.visible && contextMenu.targetPath === tab.path
        }"
        @click="router.push(tab.path)"
        @contextmenu.prevent="openContextMenu($event, tab)"
      >
        <span v-if="route.fullPath === tab.path" class="active-dot" />
        <span>{{ tab.title }}</span>
        <button
          type="button"
          class="tab-more"
          title="页签操作"
          aria-label="页签操作"
          @click.stop="toggleTabMenu($event, tab)"
        >
          <el-icon><ArrowDown /></el-icon>
        </button>
        <span v-if="!tab.affix" class="tab-close" @click.stop="closeTab(tab.path)">×</span>
      </div>
    </div>

    <!-- 标签内操作菜单 / 右键菜单 -->
    <Teleport to="body">
      <ul
        v-if="contextMenu.visible"
        class="tab-ctx-menu"
        :style="{ left: `${contextMenu.x}px`, top: `${contextMenu.y}px` }"
        @click.stop
      >
        <li @click="runAction('refresh', contextMenu.targetPath)">
          <el-icon><Refresh /></el-icon>
          <span>刷新当前页</span>
        </li>
        <li class="divider" />
        <li
          :class="{ disabled: !ctxCaps.canCloseCurrent }"
          @click="ctxCaps.canCloseCurrent && runAction('closeCurrent', contextMenu.targetPath)"
        >
          <el-icon><Close /></el-icon>
          <span>关闭当前</span>
        </li>
        <li
          :class="{ disabled: !ctxCaps.canCloseLeft }"
          @click="ctxCaps.canCloseLeft && runAction('closeLeft', contextMenu.targetPath)"
        >
          <el-icon><Back /></el-icon>
          <span>关闭左侧</span>
        </li>
        <li
          :class="{ disabled: !ctxCaps.canCloseRight }"
          @click="ctxCaps.canCloseRight && runAction('closeRight', contextMenu.targetPath)"
        >
          <el-icon><Right /></el-icon>
          <span>关闭右侧</span>
        </li>
        <li
          :class="{ disabled: !ctxCaps.canCloseOthers }"
          @click="ctxCaps.canCloseOthers && runAction('closeOthers', contextMenu.targetPath)"
        >
          <el-icon><Remove /></el-icon>
          <span>关闭其他</span>
        </li>
        <li class="divider" />
        <li
          :class="{ disabled: !ctxCaps.canCloseAll }"
          @click="ctxCaps.canCloseAll && runAction('closeAll', contextMenu.targetPath)"
        >
          <el-icon><CircleClose /></el-icon>
          <span>关闭全部</span>
        </li>
      </ul>
    </Teleport>
  </div>
</template>

<style lang="scss" scoped>
.tabs-bar {
  height: 40px;
  padding: 0 14px 0 18px;
  border-bottom: 1px solid var(--slim-border);
  background: var(--slim-bg-subtle);
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}

.tabs-scroll {
  flex: 1;
  min-width: 0;
  display: flex;
  align-items: center;
  gap: 4px;
  overflow-x: auto;

  &::-webkit-scrollbar {
    height: 3px;
  }
}

.tab-chip {
  height: 28px;
  padding: 0 11px;
  border-radius: var(--slim-radius);
  border: 1px solid transparent;
  background: transparent;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  color: var(--slim-text-secondary);
  cursor: pointer;
  white-space: nowrap;
  user-select: none;
  transition:
    background-color 0.15s ease,
    color 0.15s ease,
    box-shadow 0.15s ease,
    border-color 0.15s ease;

  &:hover {
    color: var(--slim-text-primary);
    background: color-mix(in oklab, var(--slim-bg-surface) 72%, transparent);
  }

  &.active {
    background: var(--slim-bg-surface);
    border-color: var(--slim-border);
    color: var(--slim-primary);
    font-weight: 600;
    box-shadow: 0 1px 3px rgba(15, 23, 42, 0.06);
  }
  &:hover,
  &.active,
  &.menu-open {
    .tab-more {
      opacity: 0.72;
    }
  }
}

.active-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--slim-primary);
  box-shadow: 0 0 0 2.5px var(--slim-primary-soft);
}

.tab-more {
  @include flex-center($inline: true);
  width: 16px;
  height: 16px;
  padding: 0;
  border: 0;
  border-radius: 50%;
  background: transparent;
  color: inherit;
  font-size: 11px;
  line-height: 1;
  cursor: pointer;
  opacity: 0;
  transition:
    background-color 0.14s ease,
    opacity 0.14s ease,
    color 0.14s ease;

  &:hover {
    opacity: 1 !important;
    background: var(--slim-border);
    color: var(--slim-text-primary);
  }
}

.tab-close {
  @include flex-center($inline: true);
  width: 16px;
  height: 16px;
  border-radius: 50%;
  font-size: 14px;
  line-height: 1;
  opacity: 0.55;
  transition:
    background-color 0.14s ease,
    opacity 0.14s ease,
    color 0.14s ease;

  &:hover {
    opacity: 1;
    background: var(--slim-border);
    color: var(--slim-text-primary);
  }
}
</style>

<style lang="scss">
.tab-ctx-menu {
  position: fixed;
  z-index: 3000;
  min-width: 142px;
  margin: 0;
  padding: 5px 0;
  list-style: none;
  background: var(--slim-bg-surface, #ffffff);
  border: 1px solid var(--slim-border-strong, #e2e8f0);
  border-radius: var(--slim-radius, 6px);
  box-shadow: 0 8px 24px rgba(15, 23, 42, 0.12);
  font-family: var(--slim-font-sans);
  font-size: 13px;

  li {
    display: flex;
    align-items: center;
    gap: 8px;
    padding: 7px 14px;
    color: var(--slim-text-primary, #1e293b);
    cursor: pointer;
    transition:
      background-color 0.12s ease,
      color 0.12s ease;

    &:hover:not(.disabled):not(.divider) {
      background: var(--slim-primary-soft);
      color: var(--slim-primary);
    }

    &.disabled {
      color: var(--slim-text-muted, #94a3b8);
      opacity: 0.55;
      cursor: not-allowed;
    }

    &.divider {
      height: 1px;
      margin: 4px 0;
      padding: 0;
      background: var(--slim-border, #e2e8f0);
      cursor: default;
    }
  }
}
</style>
