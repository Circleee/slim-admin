<script setup lang="ts">
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { ElMessage, ElMessageBox, type ElTree } from 'element-plus'
import {
  deleteMenuApi,
  fetchMenuModules,
  fetchMenuTree,
  type MenuModuleRecord,
  type MenuNode
} from '@/api/system'
import { useUserStore } from '@/stores/user'
import MenuDetailPanel from './components/MenuDetailPanel.vue'
import MenuEditDrawer, { type NavTreeNode } from './components/MenuEditDrawer.vue'
import MenuModuleDrawer from './components/MenuModuleDrawer.vue'

const userStore = useUserStore()
const modules = ref<MenuModuleRecord[]>([])
const activeModuleCode = ref('admin')
const rawTree = ref<MenuNode[]>([])
const loading = ref(false)
const moduleLoading = ref(false)
const keyword = ref('')
const treeRef = ref<InstanceType<typeof ElTree> | null>(null)
const editDrawerRef = ref<InstanceType<typeof MenuEditDrawer> | null>(null)
const moduleDrawerVisible = ref(false)
const activeId = ref('')

const activeModule = computed<MenuModuleRecord | null>(
  () => modules.value.find((m) => m.moduleCode === activeModuleCode.value) || null
)

const nodeMap = computed(() => {
  const map = new Map<string, MenuNode>()
  const walk = (nodes: MenuNode[]) => {
    for (const n of nodes) {
      map.set(n.id, n)
      if (n.children?.length) walk(n.children)
    }
  }
  walk(rawTree.value)
  return map
})

const navTree = computed<NavTreeNode[]>(() => {
  const build = (nodes: MenuNode[]): NavTreeNode[] => {
    const out: NavTreeNode[] = []
    for (const n of nodes) {
      if (n.menuType === 'F') continue
      const children = n.children || []
      const buttonCount = children.filter((c) => c.menuType === 'F').length
      const navChildren = build(children)
      out.push({ ...n, buttonCount, navChildren })
    }
    return out
  }
  return build(rawTree.value)
})

const activeNode = computed<MenuNode | null>(() => {
  if (!activeId.value) return null
  return nodeMap.value.get(activeId.value) || null
})

const activeParentName = computed(() => {
  const node = activeNode.value
  if (!node || !node.parentId || node.parentId === '0') return '顶级目录'
  return nodeMap.value.get(node.parentId)?.menuName || '顶级目录'
})

const activeButtons = computed<MenuNode[]>(() => {
  if (!activeNode.value || activeNode.value.menuType !== 'C') return []
  return (activeNode.value.children || []).filter((c) => c.menuType === 'F')
})

const activeSubMenus = computed<Array<MenuNode & { buttonCount: number }>>(() => {
  if (!activeNode.value || activeNode.value.menuType !== 'M') return []
  return (activeNode.value.children || [])
    .filter((c) => c.menuType !== 'F')
    .map((c) => ({
      ...c,
      buttonCount: (c.children || []).filter((b) => b.menuType === 'F').length
    }))
})

watch(keyword, (val) => {
  treeRef.value?.filter(val.trim())
})

function filterTreeNode(value: string, data: Record<string, unknown>) {
  if (!value) return true
  const q = value.toLowerCase()
  const name = String(data.menuName || '').toLowerCase()
  const path = String(data.path || '').toLowerCase()
  const perm = String(data.permCode || '').toLowerCase()
  return name.includes(q) || path.includes(q) || perm.includes(q)
}

async function selectNode(id: string) {
  activeId.value = id
  await nextTick()
  treeRef.value?.setCurrentKey(id)
}

async function loadModules() {
  moduleLoading.value = true
  try {
    const list = await fetchMenuModules()
    modules.value = list
    if (list.length && !list.some((m) => m.moduleCode === activeModuleCode.value)) {
      activeModuleCode.value = list[0].moduleCode
    }
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '加载菜单模块失败')
  } finally {
    moduleLoading.value = false
  }
}

async function loadTree() {
  loading.value = true
  try {
    rawTree.value = await fetchMenuTree(activeModuleCode.value)
    await nextTick()
    if (activeId.value && nodeMap.value.has(activeId.value)) {
      treeRef.value?.setCurrentKey(activeId.value)
    } else if (navTree.value.length) {
      await selectNode(navTree.value[0].id)
    } else {
      activeId.value = ''
    }
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '加载菜单树失败')
  } finally {
    loading.value = false
  }
}

async function handleSelectModule() {
  activeId.value = ''
  keyword.value = ''
  await loadTree()
}

async function refreshAll() {
  await Promise.all([loadModules(), loadTree()])
}

async function handleModuleChanged(nextCode?: string) {
  if (nextCode) {
    activeModuleCode.value = nextCode
    activeId.value = ''
  }
  await refreshAll()
}

async function handleMenuSaved(newActiveId?: string) {
  if (newActiveId) {
    activeId.value = newActiveId
  }
  await Promise.all([loadModules(), loadTree(), userStore.refreshAccess()])
}

function openCreate(parent?: MenuNode | null, forceType?: 'M' | 'C' | 'F') {
  editDrawerRef.value?.openCreate(parent, forceType)
}

function openEdit(row: MenuNode) {
  editDrawerRef.value?.openEdit(row)
}

async function handleDelete(row: MenuNode) {
  const hasChildren = (row.children || []).length > 0
  const tip = hasChildren
    ? `「${row.menuName}」下包含子级菜单或按钮，确认一并删除吗？`
    : `确认删除「${row.menuName}」吗？`
  try {
    await ElMessageBox.confirm(tip, '删除确认', {
      confirmButtonText: '确认删除',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }
  try {
    await deleteMenuApi(row.id)
    ElMessage.success('删除成功')
    if (activeId.value === row.id) {
      activeId.value = row.parentId && row.parentId !== '0' ? row.parentId : ''
    }
    await Promise.all([loadModules(), loadTree(), userStore.refreshAccess()])
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '删除失败')
  }
}

onMounted(async () => {
  await loadModules()
  await loadTree()
})
</script>

<template>
  <div class="menu-split">
    <aside class="slim-card tree-panel">
      <div class="module-switch">
        <el-select
          v-model="activeModuleCode"
          :loading="moduleLoading"
          class="module-select"
          placeholder="选择菜单模块"
          @change="handleSelectModule"
        >
          <el-option
            v-for="mod in modules"
            :key="mod.moduleCode"
            :label="mod.moduleName"
            :value="mod.moduleCode"
          >
            <div class="module-option">
              <div class="module-option-main">
                <span class="module-option-name">{{ mod.moduleName }}</span>
                <span class="module-option-code slim-mono">{{ mod.moduleCode }}</span>
              </div>
              <div class="module-option-meta">
                <span v-if="mod.disabled" class="mini-badge is-danger">停用</span>
                <span class="module-option-count slim-mono">{{ mod.menuCount }}</span>
              </div>
            </div>
          </el-option>
        </el-select>
        <el-button @click="moduleDrawerVisible = true">模块管理</el-button>
      </div>

      <div class="tree-toolbar">
        <el-input v-model="keyword" placeholder="搜索菜单名称 / 路由 / 权限标识..." clearable />
        <div class="tree-subbar">
          <div class="tree-subbar-left">
            <el-button link @click="refreshAll">刷新</el-button>
          </div>
          <el-button v-perm="'sys:menu:add'" link type="primary" @click="openCreate(null, 'M')">
            + 新增顶级菜单
          </el-button>
        </div>
      </div>

      <div v-loading="loading" class="tree-body">
        <el-tree
          v-if="navTree.length"
          ref="treeRef"
          :data="navTree"
          node-key="id"
          highlight-current
          :expand-on-click-node="false"
          :props="{ label: 'menuName', children: 'navChildren' }"
          :filter-node-method="filterTreeNode"
          @node-click="(data: NavTreeNode) => (activeId = data.id)"
        >
          <template #default="{ data }">
            <div class="tree-node" :class="{ 'is-disabled': data.disabled }">
              <div class="tree-node-main">
                <el-icon class="tree-node-icon" :class="data.menuType === 'M' ? 'is-dir' : 'is-page'">
                  <component :is="data.icon || (data.menuType === 'M' ? 'Folder' : 'Document')" />
                </el-icon>
                <span class="tree-node-label" :class="{ 'is-dir': data.menuType === 'M' }">
                  {{ data.menuName }}
                </span>
              </div>
              <div class="tree-node-meta">
                <span v-if="data.disabled" class="mini-badge is-danger">停用</span>
                <span v-else-if="!data.visible" class="mini-badge">隐藏</span>
                <span
                  v-if="data.menuType === 'C' && data.buttonCount > 0"
                  class="btn-count"
                  title="按钮权限数"
                >
                  {{ data.buttonCount }}
                </span>
              </div>
            </div>
          </template>
        </el-tree>
        <div v-else class="empty-holder">
          <el-empty :image-size="64" description="当前模块暂无菜单" />
        </div>
      </div>
    </aside>

    <MenuDetailPanel
      :active-node="activeNode"
      :active-parent-name="activeParentName"
      :active-buttons="activeButtons"
      :active-sub-menus="activeSubMenus"
      @create="openCreate"
      @create-root="openCreate(null, 'M')"
      @edit="openEdit"
      @delete="handleDelete"
      @select-node="selectNode"
    />

    <MenuEditDrawer
      ref="editDrawerRef"
      :active-module-code="activeModuleCode"
      :active-module="activeModule"
      :nav-tree="navTree"
      :root-count="rawTree.length"
      @saved="handleMenuSaved"
    />

    <MenuModuleDrawer
      v-model:visible="moduleDrawerVisible"
      :modules="modules"
      :active-module-code="activeModuleCode"
      @changed="handleModuleChanged"
    />
  </div>
</template>

<style lang="scss" scoped>
.menu-split {
  width: 100%;
  height: 100%;
  min-height: 0;
  display: grid;
  grid-template-columns: 340px 1fr;
  gap: 12px;
}
.tree-panel {
  display: flex;
  flex-direction: column;
  min-height: 0;
  overflow: hidden;
}
.module-switch {
  flex-shrink: 0;
  padding: 12px;
  border-bottom: 1px solid var(--slim-border);
  display: flex;
  align-items: center;
  gap: 8px;
}
.module-select {
  flex: 1;
  min-width: 0;
}
.module-option {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}
.module-option-main {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}
.module-option-name {
  font-weight: 500;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.module-option-code {
  font-size: 12px;
  color: var(--slim-text-muted);
}
.module-option-meta {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-shrink: 0;
}
.module-option-count {
  font-size: 12px;
  color: var(--slim-text-muted);
}
.tree-toolbar {
  flex-shrink: 0;
  padding: 10px 12px 8px;
  border-bottom: 1px solid var(--slim-border);
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.tree-subbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}
.tree-subbar-left {
  display: flex;
  align-items: center;
  gap: 8px;
}
.tree-body {
  flex: 1;
  min-height: 0;
  padding: 10px 8px;
  overflow-y: auto;
}
.tree-body :deep(.el-tree-node__content) {
  height: 36px;
  border-radius: var(--slim-radius);
  margin-bottom: 2px;
  padding-right: 8px;
}
.tree-body :deep(.el-tree--highlight-current .el-tree-node.is-current > .el-tree-node__content) {
  background: var(--slim-primary-soft);
  color: var(--slim-primary);
}
.tree-node {
  flex: 1;
  min-width: 0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}
.tree-node.is-disabled {
  opacity: 0.55;
}
.tree-node-main {
  display: flex;
  align-items: center;
  gap: 7px;
  min-width: 0;
}
.tree-node-icon {
  font-size: 15px;
  flex-shrink: 0;
  color: var(--slim-text-muted);
}
.tree-node-icon.is-dir {
  color: var(--slim-primary);
}
.tree-node-label {
  font-size: 14px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.tree-node-label.is-dir {
  font-weight: 600;
}
.tree-node-meta {
  display: flex;
  align-items: center;
  gap: 5px;
  flex-shrink: 0;
}
.btn-count {
  min-width: 20px;
  height: 19px;
  padding: 0 6px;
  border-radius: 99px;
  background: var(--slim-bg-subtle);
  border: 1px solid var(--slim-border);
  font-size: 11.5px;
  line-height: 17px;
  text-align: center;
  color: var(--slim-text-muted);
  font-family: Consolas, monospace;
}
.mini-badge {
  padding: 1px 6px;
  border-radius: 4px;
  font-size: 11px;
  background: var(--slim-bg-subtle);
  color: var(--slim-text-muted);
}
.mini-badge.is-danger {
  background: rgba(239, 68, 68, 0.1);
  color: #dc2626;
}
.empty-holder {
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
}

@media (max-width: 1080px) {
  .menu-split {
    grid-template-columns: 1fr;
  }
}
</style>
