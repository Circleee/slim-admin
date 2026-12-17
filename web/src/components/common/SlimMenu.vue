<script lang="ts">
import type { MenuNode } from '@/api/system'

const moduleMenuCache = new Map<string, MenuNode[]>()

export function clearSlimMenuCache(moduleCode?: string) {
  if (moduleCode) {
    moduleMenuCache.delete(moduleCode.trim())
  } else {
    moduleMenuCache.clear()
  }
}
</script>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import type { MenuInstance } from 'element-plus'
import { fetchUserMenuTree } from '@/api/system'
import SlimMenuItems from './SlimMenuItems.vue'

const props = withDefaults(
  defineProps<{
    /** 菜单方向：vertical 竖版侧栏 / horizontal 横版顶栏 */
    mode?: 'vertical' | 'horizontal'
    /** 菜单模块编码（传入且未显式传 menus 时，自动按模块拉取当前用户授权菜单树） */
    moduleCode?: string
    /** 外部受控菜单树（传入后优先使用，不再发接口请求） */
    menus?: MenuNode[]
    /** 外部受控激活索引（不传时自动联动当前路由） */
    activeIndex?: string
    /** 竖版模式是否折叠 */
    collapse?: boolean
    /** 竖版模式是否手风琴只展开一个子菜单 */
    uniqueOpened?: boolean
    /** 横版模式超出宽度是否自动收折到省略子菜单 */
    ellipsis?: boolean
    /** 点击菜单时是否自动执行默认导航（站内跳转 / 外链新窗口打开） */
    autoNavigate?: boolean
    /** 容器外观风格：transparent 透明融入 / card 独立卡片 / sidebar 侧边栏语义色 */
    surface?: 'transparent' | 'card' | 'sidebar'
    /** 节点索引模式：path 按路径（默认）/ id 按主键 */
    indexMode?: 'path' | 'id'
    /** 空状态文案 */
    emptyText?: string
  }>(),
  {
    mode: 'vertical',
    moduleCode: '',
    menus: undefined,
    activeIndex: undefined,
    collapse: false,
    uniqueOpened: false,
    ellipsis: true,
    autoNavigate: true,
    surface: 'transparent',
    indexMode: 'path',
    emptyText: '暂无可用菜单'
  }
)

const emit = defineEmits<{
  select: [node: MenuNode, index: string]
  loaded: [menus: MenuNode[]]
  error: [err: unknown]
}>()

const route = useRoute()
const router = useRouter()

const menuRef = ref<MenuInstance | null>(null)
const loading = ref(false)
const loadError = ref(false)
const remoteMenus = ref<MenuNode[]>([])

function filterVisibleTree(nodes: MenuNode[]): MenuNode[] {
  const result: MenuNode[] = []
  for (const node of nodes || []) {
    if (node.disabled || node.visible === false || node.menuType === 'F') continue
    if (node.menuType === 'M') {
      const children = filterVisibleTree(node.children || [])
      if (children.length > 0) {
        result.push({ ...node, children })
      }
    } else if (node.menuType === 'C') {
      result.push({ ...node, children: [] })
    }
  }
  return result
}

const rawMenus = computed<MenuNode[]>(() => (props.menus !== undefined ? props.menus : remoteMenus.value))
const visibleMenus = computed<MenuNode[]>(() => filterVisibleTree(rawMenus.value))

function normalizeRouteKey(raw: string): string {
  const trimmed = (raw || '').trim()
  if (!trimmed) return ''
  try {
    return decodeURIComponent(trimmed)
  } catch {
    return trimmed
  }
}

const nodeIndexMap = computed<Map<string, MenuNode>>(() => {
  const map = new Map<string, MenuNode>()
  const walk = (list: MenuNode[]) => {
    for (const item of list) {
      map.set(item.id, item)
      if (item.path) {
        map.set(item.path, item)
        map.set(normalizeRouteKey(item.path), item)
      }
      if (item.children?.length) walk(item.children)
    }
  }
  walk(rawMenus.value)
  return map
})

function findMenuByKey(key: string): MenuNode | undefined {
  return nodeIndexMap.value.get(key) || nodeIndexMap.value.get(normalizeRouteKey(key))
}

const resolvedActiveIndex = computed<string>(() => {
  if (props.activeIndex !== undefined) return props.activeIndex
  const fullPath = route?.fullPath || ''
  const basePath = route?.path || ''
  const matched = findMenuByKey(fullPath) || findMenuByKey(basePath)
  if (matched) {
    if (matched.activePath?.trim()) {
      const override = findMenuByKey(matched.activePath.trim())
      if (override) {
        return props.indexMode === 'id' ? override.id : override.path || override.id
      }
      return matched.activePath.trim()
    }
    return props.indexMode === 'id' ? matched.id : matched.path || matched.id
  }
  return fullPath || basePath
})

let fetchSeq = 0

async function loadMenus(forceRefresh = false) {
  if (props.menus !== undefined) {
    loadError.value = false
    return
  }
  const code = props.moduleCode?.trim()
  if (!code) {
    remoteMenus.value = []
    loadError.value = false
    return
  }
  if (!forceRefresh && moduleMenuCache.has(code)) {
    remoteMenus.value = moduleMenuCache.get(code) || []
    loadError.value = false
    emit('loaded', remoteMenus.value)
    return
  }
  const seq = ++fetchSeq
  loading.value = true
  loadError.value = false
  try {
    const data = await fetchUserMenuTree(code)
    if (seq !== fetchSeq) return
    const list = Array.isArray(data) ? data : []
    moduleMenuCache.set(code, list)
    remoteMenus.value = list
    emit('loaded', list)
  } catch (err) {
    if (seq !== fetchSeq) return
    loadError.value = true
    emit('error', err)
  } finally {
    if (seq === fetchSeq) {
      loading.value = false
    }
  }
}

watch(
  () => [props.moduleCode, props.menus] as const,
  () => {
    void loadMenus(false)
  },
  { immediate: true }
)

function handleSelect(index: string) {
  const node = findMenuByKey(index)
  if (node) {
    emit('select', node, index)
  }
  if (!props.autoNavigate) {
    return
  }
  if (node?.openMode === 'BLANK' || /^https?:\/\//i.test(index)) {
    const targetUrl = (node?.path || index).trim()
    if (/^https?:\/\//i.test(targetUrl)) {
      window.open(targetUrl, '_blank', 'noopener,noreferrer')
    }
    menuRef.value?.updateActiveIndex(resolvedActiveIndex.value)
    return
  }
  const target = node?.redirect?.trim() || node?.path?.trim() || index
  if (target && !/^https?:\/\//i.test(target)) {
    void router.push(target)
  }
}

defineExpose({
  refresh: () => loadMenus(true),
  open: (index: string) => menuRef.value?.open(index),
  close: (index: string) => menuRef.value?.close(index),
  updateActiveIndex: (index: string) => menuRef.value?.updateActiveIndex(index)
})
</script>

<template>
  <div
    class="slim-menu-shell"
    :class="[`is-${mode}`, `surface-${surface}`, { 'is-collapsed': mode === 'vertical' && collapse }]"
  >
    <div v-if="loading && visibleMenus.length === 0" class="slim-menu-state">
      <span>加载菜单中...</span>
    </div>

    <div v-else-if="loadError && visibleMenus.length === 0" class="slim-menu-state is-error">
      <span>菜单加载失败</span>
      <el-button link type="primary" @click="loadMenus(true)">重试</el-button>
    </div>

    <div v-else-if="visibleMenus.length === 0" class="slim-menu-state">
      <span>{{ emptyText }}</span>
    </div>

    <el-menu
      v-else
      ref="menuRef"
      :class="mode === 'horizontal' ? 'slim-top-menu slim-menu-core' : 'slim-side-menu slim-menu-core'"
      :mode="mode"
      :default-active="resolvedActiveIndex"
      :collapse="mode === 'vertical' ? collapse : false"
      :collapse-transition="false"
      :unique-opened="mode === 'vertical' ? uniqueOpened : false"
      :ellipsis="mode === 'horizontal' ? ellipsis : false"
      @select="handleSelect"
    >
      <SlimMenuItems :nodes="visibleMenus" :index-mode="indexMode" />
    </el-menu>
  </div>
</template>

<style lang="scss" scoped>
.slim-menu-shell {
  width: 100%;
  min-width: 0;

  &.is-vertical {
    height: 100%;
    overflow-y: auto;
    overflow-x: hidden;
    padding: 8px 0;

    &::-webkit-scrollbar {
      width: 5px;
    }

    &::-webkit-scrollbar-thumb {
      background: var(--slim-border-strong);
      border-radius: 999px;
    }
  }

  &.is-horizontal {
    display: flex;
    align-items: center;
    flex: 1;
    min-width: 0;
  }

  &.surface-card {
    background: var(--slim-bg-surface);
    border: 1px solid var(--slim-border);
    border-radius: var(--slim-radius-lg);

    &.is-vertical {
      :deep(.slim-side-menu.el-menu) {
        --el-menu-text-color: var(--slim-text-secondary);
        --el-menu-active-color: var(--slim-primary);
        --el-menu-hover-bg-color: var(--slim-primary-soft);
      }

      :deep(.slim-side-menu .el-menu-item.is-active) {
        background-color: var(--slim-primary-soft) !important;
        color: var(--slim-primary) !important;
      }
    }

    &.is-horizontal {
      padding: 0 12px;
    }
  }

  &.surface-sidebar {
    background: var(--slim-bg-sidebar);
  }
}

.slim-menu-core {
  width: 100%;
  min-width: 0;
}

.slim-menu-state {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: 14px 16px;
  font-size: var(--slim-font-size, 14px);
  color: var(--slim-text-muted);

  &.is-error {
    color: var(--slim-danger);
  }
}
</style>
