<script setup lang="ts">
import { nextTick, ref } from 'vue'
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

function setModuleTreeRef(moduleCode: string, el: unknown) {
  if (el) {
    moduleTreeRefs.set(moduleCode, el as InstanceType<typeof ElTree>)
  } else {
    moduleTreeRefs.delete(moduleCode)
  }
}

function collectLeafIds(nodes: MenuNode[], out = new Set<string>()): Set<string> {
  for (const n of nodes) {
    if (!n.children || n.children.length === 0) {
      out.add(n.id)
    } else {
      collectLeafIds(n.children, out)
    }
  }
  return out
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
  role.value = row
  visible.value = true
  try {
    const [groups, assignedIds] = await Promise.all([fetchMenuTreeByModules(), fetchRoleMenuIds(row.id)])
    moduleGroups.value = groups
    activeModule.value = groups[0]?.moduleCode || 'admin'
    await nextTick()
    for (const grp of groups) {
      const leafSet = collectLeafIds(grp.menus)
      const checkedLeafIds = assignedIds.filter((id) => leafSet.has(id))
      moduleTreeRefs.get(grp.moduleCode)?.setCheckedKeys(checkedLeafIds, false)
    }
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '加载权限树失败')
  }
}

function checkAllActiveModule() {
  const grp = moduleGroups.value.find((g) => g.moduleCode === activeModule.value)
  if (!grp) return
  moduleTreeRefs.get(grp.moduleCode)?.setCheckedKeys(collectAllIds(grp.menus), false)
}

function clearActiveModule() {
  moduleTreeRefs.get(activeModule.value)?.setCheckedKeys([], false)
}

async function submit() {
  if (!role.value) return
  const allIdSet = new Set<string>()
  for (const grp of moduleGroups.value) {
    const tree = moduleTreeRefs.get(grp.moduleCode)
    if (!tree) continue
    const checked = tree.getCheckedKeys(false) as string[]
    const halfChecked = tree.getHalfCheckedKeys() as string[]
    checked.forEach((id) => allIdSet.add(id))
    halfChecked.forEach((id) => allIdSet.add(id))
  }
  const allIds = Array.from(allIdSet)
  saving.value = true
  try {
    await assignRoleMenusApi(role.value.id, allIds)
    ElMessage.success(`角色「${role.value.roleName}」权限授权已保存（共 ${allIds.length} 项）`)
    visible.value = false
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '保存授权失败')
  } finally {
    saving.value = false
  }
}

defineExpose({ open })
</script>

<template>
  <el-drawer v-model="visible" :title="`菜单与按钮授权 · ${role?.roleName || ''}`" size="520px">
    <div class="perm-tip">
      按菜单模块分别勾选目录、菜单与按钮权限；超级管理员（
      <span class="fa-mono">ROLE_ADMIN</span>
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
          <span class="fa-mono perm-mod-code">{{ grp.moduleCode }}</span>
          <el-tag v-if="grp.disabled" type="danger" effect="light">停用</el-tag>
        </button>
      </div>
      <div class="perm-module-ops">
        <el-button link type="primary" @click="checkAllActiveModule">全选本模块</el-button>
        <el-button link type="danger" @click="clearActiveModule">清空本模块</el-button>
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
            <span v-if="data.permCode" class="fa-mono perm-code">{{ data.permCode }}</span>
          </div>
        </template>
      </el-tree>
      <el-empty v-else :image-size="60" description="当前菜单模块暂未配置菜单节点" />
    </div>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
    </template>
  </el-drawer>
</template>

<style lang="scss" scoped>
.perm-tip {
  font-size: 12.5px;
  color: var(--fa-text-muted);
  margin-bottom: 12px;
  padding: 10px 12px;
  border-radius: var(--fa-radius);
  background: var(--fa-bg-subtle);
  border: 1px solid var(--fa-border);
}
.perm-module-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  flex-wrap: wrap;
  margin-bottom: 12px;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--fa-border);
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
  border-radius: var(--fa-radius);
  border: 1px solid var(--fa-border);
  background: var(--fa-bg-subtle);
  color: var(--fa-text-secondary);
  font-size: 13px;
  font-weight: 500;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  cursor: pointer;
  transition: all 0.14s ease;
}
.perm-mod-tab:hover {
  border-color: var(--fa-primary);
  color: var(--fa-text-primary);
}
.perm-mod-tab.active {
  border-color: var(--fa-primary);
  background: var(--fa-primary-soft);
  color: var(--fa-primary);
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
  color: var(--fa-text-muted);
}
</style>
