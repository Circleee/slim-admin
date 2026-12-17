<script setup lang="ts">
import { hasRegisteredIcon } from '@/plugins/icons'

export interface RecursiveMenuNode {
  id: string
  menuType: string
  menuName: string
  path?: string
  icon?: string
  openMode?: string
  showParent?: boolean
  extraIcon?: string
  children?: RecursiveMenuNode[]
}

const props = withDefaults(
  defineProps<{
    nodes: RecursiveMenuNode[]
    indexMode?: 'path' | 'id'
    fallbackIcon?: string
  }>(),
  {
    indexMode: 'path',
    fallbackIcon: 'Document'
  }
)

function resolveIndex(node: RecursiveMenuNode): string {
  return props.indexMode === 'id' ? node.id : node.path || node.id
}

/**
 * 目录下仅 1 个可见叶子子菜单且 showParent === false 时，直接提升展示该唯一子菜单
 */
function resolvePromotedChild(node: RecursiveMenuNode): RecursiveMenuNode | null {
  if (node.menuType !== 'M' || node.showParent !== false) return null
  const children = node.children || []
  if (children.length === 1 && children[0].menuType === 'C') {
    const child = children[0]
    return {
      ...child,
      icon: child.icon || node.icon,
      extraIcon: child.extraIcon || node.extraIcon
    }
  }
  return null
}

function isIconName(extra?: string): boolean {
  return hasRegisteredIcon(extra?.trim())
}
</script>

<template>
  <template v-for="node in nodes" :key="node.id">
    <!-- 单子菜单直接提升展示（showParent=false） -->
    <el-menu-item v-if="resolvePromotedChild(node)" :index="resolveIndex(resolvePromotedChild(node)!)">
      <el-icon>
        <component :is="resolvePromotedChild(node)!.icon || fallbackIcon" />
      </el-icon>
      <template #title>
        <span class="slim-menu-title-wrap">
          <span class="slim-menu-label">{{ resolvePromotedChild(node)!.menuName }}</span>
          <el-icon v-if="isIconName(resolvePromotedChild(node)!.extraIcon)" class="slim-menu-extra-icon">
            <component :is="resolvePromotedChild(node)!.extraIcon!.trim()" />
          </el-icon>
          <span v-else-if="resolvePromotedChild(node)!.extraIcon" class="slim-menu-extra-badge">
            {{ resolvePromotedChild(node)!.extraIcon }}
          </span>
          <el-icon
            v-else-if="resolvePromotedChild(node)!.openMode === 'BLANK'"
            class="slim-menu-extra-icon is-muted"
          >
            <TopRight />
          </el-icon>
        </span>
      </template>
    </el-menu-item>

    <!-- 目录节点（含多个子项或 showParent=true） -->
    <el-sub-menu
      v-else-if="node.menuType === 'M' && node.children && node.children.length > 0"
      :index="node.id"
    >
      <template #title>
        <el-icon><component :is="node.icon || 'Folder'" /></el-icon>
        <span class="slim-menu-title-wrap">
          <span class="slim-menu-label">{{ node.menuName }}</span>
          <el-icon v-if="isIconName(node.extraIcon)" class="slim-menu-extra-icon">
            <component :is="node.extraIcon!.trim()" />
          </el-icon>
          <span v-else-if="node.extraIcon" class="slim-menu-extra-badge">
            {{ node.extraIcon }}
          </span>
        </span>
      </template>
      <MenuTreeItems :nodes="node.children" :index-mode="indexMode" :fallback-icon="fallbackIcon" />
    </el-sub-menu>

    <!-- 常规菜单 / 内嵌 iframe / 外链叶子项 -->
    <el-menu-item
      v-else-if="indexMode === 'id' ? node.menuType === 'C' : Boolean(node.path)"
      :index="resolveIndex(node)"
    >
      <el-icon><component :is="node.icon || fallbackIcon" /></el-icon>
      <template #title>
        <span class="slim-menu-title-wrap">
          <span class="slim-menu-label">{{ node.menuName }}</span>
          <el-icon v-if="isIconName(node.extraIcon)" class="slim-menu-extra-icon">
            <component :is="node.extraIcon!.trim()" />
          </el-icon>
          <span v-else-if="node.extraIcon" class="slim-menu-extra-badge">
            {{ node.extraIcon }}
          </span>
          <el-icon v-else-if="node.openMode === 'BLANK'" class="slim-menu-extra-icon is-muted">
            <TopRight />
          </el-icon>
        </span>
      </template>
    </el-menu-item>
  </template>
</template>
