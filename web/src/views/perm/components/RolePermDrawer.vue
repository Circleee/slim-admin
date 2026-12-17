<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, ref } from 'vue'
import { ElMessage, type ElTree } from 'element-plus'
import {
  assignRoleMenusApi,
  fetchMenuTreeByModules,
  fetchRoleMenuIds,
  type MenuNode,
  type ModuleMenuGroup,
  type RoleRecord
} from '@/api/system'

const visible = ref(false)
const saving = ref(false)
const role = ref<RoleRecord | null>(null)
const moduleGroups = ref<ModuleMenuGroup[]>([])
const activeModule = ref('admin')
const moduleTreeRefs = new Map<string, InstanceType<typeof ElTree>>()
const standaloneParents = new Set<string>()
const loadedRoleId = ref<string>()
const canSave = computed(
  () => visible.value && !saving.value && !!loadedRoleId.value && loadedRoleId.value === role.value?.id
)
let requestSeq = 0

function reset() {
  requestSeq++
  saving.value = false
  loadedRoleId.value = undefined
  moduleGroups.value = []
  moduleTreeRefs.clear()
  standaloneParents.clear()
}

function close() {
  visible.value = false
  reset()
}

onBeforeUnmount(reset)

function setModuleTreeRef(moduleCode: string, el: unknown) {
  if (el) {
    moduleTreeRefs.set(moduleCode, el as InstanceType<typeof ElTree>)
  } else {
    moduleTreeRefs.delete(moduleCode)
  }
}

function restoreChecks(tree: InstanceType<typeof ElTree>, nodes: MenuNode[], assigned: Set<string>) {
  let hasSelection = false
  for (const node of nodes) {
    if (node.children?.length && restoreChecks(tree, node.children, assigned)) {
      hasSelection = true
    } else if (assigned.has(node.id)) {
      tree.setChecked(node.id, true, false)
      if (node.children?.length) standaloneParents.add(node.id)
      hasSelection = true
    }
  }
  return hasSelection
}

function handleCheck(moduleCode: string, node: MenuNode) {
  const tree = moduleTreeRefs.get(moduleCode)
  if (!tree) return
  if (standaloneParents.has(node.id)) tree.setChecked(node.id, false, true)
  for (const id of standaloneParents) {
    const parent = tree.getNode(id)
    if (
      parent &&
      (!parent.checked || parent.childNodes.some((child) => child.checked || child.indeterminate))
    ) {
      standaloneParents.delete(id)
    }
  }
}

function collectAllIds(nodes: MenuNode[], out: string[] = []): string[] {
  for (const n of nodes) {
    out.push(n.id)
    if (n.children?.length) {
      collectAllIds(n.children, out)
    }
  }
  return out
}

function typeLabel(t: string) {
  if (t === 'M') return '目录'
  if (t === 'C') return '菜单'
  return '按钮'
}

async function open(row: RoleRecord) {
  reset()
  const seq = requestSeq
  const roleId = row.id
  role.value = row
  visible.value = true
  try {
    const [groups, assignedIds] = await Promise.all([fetchMenuTreeByModules(), fetchRoleMenuIds(roleId)])
    if (seq !== requestSeq || role.value?.id !== roleId) return
    moduleGroups.value = groups
    activeModule.value = groups[0]?.moduleCode || 'admin'
    await nextTick()
    if (seq !== requestSeq || role.value?.id !== roleId) return
    const assigned = new Set(assignedIds)
    for (const grp of groups) {
      if (!grp.menus.length) continue
      const tree = moduleTreeRefs.get(grp.moduleCode)
      if (!tree) throw new Error('加载权限树失败')
      restoreChecks(tree, grp.menus, assigned)
    }
    if (moduleTreeRefs.size) loadedRoleId.value = roleId
  } catch (err: unknown) {
    if (seq !== requestSeq) return
    moduleGroups.value = []
    ElMessage.error(err instanceof Error ? err.message : '加载权限树失败')
  }
}

function setActiveModule(checked: boolean) {
  const grp = moduleGroups.value.find((g) => g.moduleCode === activeModule.value)
  if (!grp) return
  const ids = collectAllIds(grp.menus)
  ids.forEach((id) => standaloneParents.delete(id))
  moduleTreeRefs.get(grp.moduleCode)?.setCheckedKeys(checked ? ids : [], false)
}

async function submit() {
  if (!canSave.value || !role.value) return
  const seq = requestSeq
  const { id, roleName } = role.value
  const allIdSet = new Set<string>()
  for (const grp of moduleGroups.value) {
    if (!grp.menus.length) continue
    const tree = moduleTreeRefs.get(grp.moduleCode)
    if (!tree) return
    const checked = tree.getCheckedKeys(false) as string[]
    const halfChecked = tree.getHalfCheckedKeys() as string[]
    checked.forEach((id) => allIdSet.add(id))
    halfChecked.forEach((id) => allIdSet.add(id))
  }
  const allIds = Array.from(allIdSet)
  saving.value = true
  try {
    await assignRoleMenusApi(id, allIds)
    if (seq !== requestSeq || role.value?.id !== id) return
    ElMessage.success(`角色「${roleName}」权限授权已保存（共 ${allIds.length} 项）`)
    close()
  } catch (err: unknown) {
    if (seq !== requestSeq || role.value?.id !== id) return
    ElMessage.error(err instanceof Error ? err.message : '保存授权失败')
  } finally {
    if (seq === requestSeq) saving.value = false
  }
}

defineExpose({ open })
</script>

<template>
  <el-drawer
    :model-value="visible"
    :title="`菜单与按钮授权 · ${role?.roleName || ''}`"
    size="520px"
    @close="close"
  >
    <div class="perm-tip">
      按菜单模块分别勾选目录、菜单与按钮权限；超级管理员（
      <span class="slim-mono">ROLE_ADMIN</span>
      ）默认拥有全部权限。
    </div>
    <div class="perm-module-bar">
      <div class="perm-module-tabs">
        <button
          v-for="grp in moduleGroups"
          :key="grp.moduleCode"
          type="button"
          class="perm-mod-tab"
          :class="{ active: activeModule === grp.moduleCode }"
          @click="activeModule = grp.moduleCode"
        >
          <span>{{ grp.moduleName }}</span>
          <span class="slim-mono perm-mod-code">{{ grp.moduleCode }}</span>
          <el-tag v-if="grp.disabled" type="danger" effect="light">停用</el-tag>
        </button>
      </div>
      <div class="perm-module-ops">
        <el-button link type="primary" @click="setActiveModule(true)">全选本模块</el-button>
        <el-button link type="danger" @click="setActiveModule(false)">清空本模块</el-button>
      </div>
    </div>
    <div
      v-for="grp in moduleGroups"
      v-show="activeModule === grp.moduleCode"
      :key="grp.moduleCode"
      class="perm-tree-wrap"
    >
      <el-tree
        v-if="grp.menus.length"
        :ref="(el: unknown) => setModuleTreeRef(grp.moduleCode, el)"
        :data="grp.menus"
        node-key="id"
        show-checkbox
        default-expand-all
        :props="{ label: 'menuName', children: 'children' }"
        @check="(node: MenuNode) => handleCheck(grp.moduleCode, node)"
      >
        <template #default="{ data }">
          <div class="tree-item">
            <el-tag
              :type="data.menuType === 'M' ? 'info' : data.menuType === 'C' ? 'primary' : 'warning'"
              effect="light"
            >
              {{ typeLabel(data.menuType) }}
            </el-tag>
            <span>{{ data.menuName }}</span>
            <span v-if="data.permCode" class="slim-mono perm-code">{{ data.permCode }}</span>
          </div>
        </template>
      </el-tree>
      <el-empty v-else :image-size="60" description="当前菜单模块暂未配置菜单节点" />
    </div>
    <template #footer>
      <el-button @click="close">取消</el-button>
      <el-button type="primary" :disabled="!canSave" :loading="saving" @click="submit">保存</el-button>
    </template>
  </el-drawer>
</template>

<style lang="scss" scoped>
.perm-tip {
  font-size: 12.5px;
  color: var(--slim-text-muted);
  margin-bottom: 12px;
  padding: 10px 12px;
  border-radius: var(--slim-radius);
  background: var(--slim-bg-subtle);
  border: 1px solid var(--slim-border);
}
.perm-module-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  flex-wrap: wrap;
  margin-bottom: 12px;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--slim-border);
}
.perm-module-tabs {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}
.perm-mod-tab {
  height: 32px;
  padding: 0 11px;
  border-radius: var(--slim-radius);
  border: 1px solid var(--slim-border);
  background: var(--slim-bg-subtle);
  color: var(--slim-text-secondary);
  font-size: 13px;
  font-weight: 500;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  cursor: pointer;
  transition: all 0.14s ease;
}
.perm-mod-tab:hover {
  border-color: var(--slim-primary);
  color: var(--slim-text-primary);
}
.perm-mod-tab.active {
  border-color: var(--slim-primary);
  background: var(--slim-primary-soft);
  color: var(--slim-primary);
  font-weight: 600;
}
.perm-mod-code {
  font-size: 11.5px;
  opacity: 0.75;
}
.perm-module-ops {
  display: flex;
  align-items: center;
  gap: 8px;
}
.perm-tree-wrap {
  min-height: 220px;
}
.tree-item {
  display: flex;
  align-items: center;
  gap: 8px;
}
.perm-code {
  font-size: 12px;
  color: var(--slim-text-muted);
}
</style>
