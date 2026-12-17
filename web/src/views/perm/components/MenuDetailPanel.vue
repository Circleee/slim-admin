<script setup lang="ts">
import type { MenuNode } from '@/api/system'

defineProps<{
  activeNode: MenuNode | null
  activeParentName: string
  activeButtons: MenuNode[]
  activeSubMenus: Array<MenuNode & { buttonCount: number }>
}>()

const emit = defineEmits<{
  create: [parent: MenuNode, forceType: 'M' | 'C' | 'F']
  'create-root': []
  edit: [row: MenuNode]
  delete: [row: MenuNode]
  'select-node': [id: string]
}>()

function openModeText(mode?: string) {
  if (mode === 'IFRAME') return '内嵌 IFRAME'
  if (mode === 'BLANK') return '新窗口外链'
  return '站内页面'
}

function transitionSummary(node: MenuNode): string {
  if (!node.enterTransition && !node.leaveTransition) return ''
  return `${node.enterTransition || '默认'} / ${node.leaveTransition || '默认'}`
}
</script>

<template>
  <section class="right-col">
    <template v-if="activeNode">
      <div class="slim-card detail-card">
        <div class="detail-head">
          <div class="detail-title-row">
            <span class="detail-icon-box">
              <el-icon :size="17">
                <component :is="activeNode.icon || (activeNode.menuType === 'M' ? 'Folder' : 'Document')" />
              </el-icon>
            </span>
            <span class="detail-name">{{ activeNode.menuName }}</span>
            <el-tag :type="activeNode.menuType === 'M' ? 'info' : 'primary'" effect="light">
              {{ activeNode.menuType === 'M' ? '目录' : '菜单' }}
            </el-tag>
            <el-tag :type="activeNode.disabled ? 'danger' : 'success'" effect="light">
              {{ activeNode.disabled ? '停用' : '正常' }}
            </el-tag>
            <el-tag v-if="activeNode.openMode === 'IFRAME'" type="primary" effect="plain">IFRAME 内嵌</el-tag>
            <el-tag v-if="activeNode.openMode === 'BLANK'" type="info" effect="plain">外链</el-tag>
            <el-tag v-if="!activeNode.visible" type="warning" effect="light">侧栏隐藏</el-tag>
            <el-tag
              v-if="activeNode.menuType === 'C' && activeNode.keepAlive === false"
              type="info"
              effect="light"
            >
              不缓存
            </el-tag>
            <el-tag v-if="activeNode.fixedTag" type="success" effect="plain">固定页签</el-tag>
            <el-tag v-if="activeNode.hiddenTag" type="warning" effect="plain">隐藏页签</el-tag>
            <el-tag
              v-if="activeNode.menuType === 'M' && activeNode.showParent === false"
              type="info"
              effect="plain"
            >
              单子项提升
            </el-tag>
            <el-tag v-if="activeNode.extraIcon" effect="light">徽标：{{ activeNode.extraIcon }}</el-tag>
          </div>
          <div class="detail-actions">
            <el-button
              v-if="activeNode.menuType === 'M'"
              v-perm="'sys:menu:add'"
              type="primary"
              plain
              @click="emit('create', activeNode, 'C')"
            >
              + 新增子菜单
            </el-button>
            <el-button v-perm="'sys:menu:edit'" @click="emit('edit', activeNode)">编辑</el-button>
            <el-button v-perm="'sys:menu:delete'" type="danger" plain @click="emit('delete', activeNode)">
              删除
            </el-button>
          </div>
        </div>

        <div class="meta-strip">
          <div class="meta-item">
            <span class="meta-label">上级目录</span>
            <span class="meta-value">{{ activeParentName }}</span>
          </div>
          <div class="meta-item">
            <span class="meta-label">路由地址</span>
            <span class="meta-value slim-mono">{{ activeNode.path || '-' }}</span>
          </div>
          <div class="meta-item">
            <span class="meta-label">权限标识</span>
            <span class="meta-value slim-mono">{{ activeNode.permCode || '-' }}</span>
          </div>
          <div class="meta-item">
            <span class="meta-label">页面组件 / 打开方式</span>
            <span class="meta-value slim-mono">
              {{ activeNode.component || openModeText(activeNode.openMode) }}
            </span>
          </div>
          <div v-if="activeNode.frameSrc" class="meta-item">
            <span class="meta-label">
              内嵌地址（{{ activeNode.frameLoading === false ? '无加载动画' : '加载动画' }}）
            </span>
            <span class="meta-value slim-mono" :title="activeNode.frameSrc">{{ activeNode.frameSrc }}</span>
          </div>
          <div v-if="activeNode.activePath" class="meta-item">
            <span class="meta-label">高亮归属菜单</span>
            <span class="meta-value slim-mono">{{ activeNode.activePath }}</span>
          </div>
          <div v-if="activeNode.redirect" class="meta-item">
            <span class="meta-label">默认重定向</span>
            <span class="meta-value slim-mono">{{ activeNode.redirect }}</span>
          </div>
          <div v-if="transitionSummary(activeNode)" class="meta-item">
            <span class="meta-label">进 / 离场动效</span>
            <span class="meta-value slim-mono">{{ transitionSummary(activeNode) }}</span>
          </div>
        </div>
      </div>

      <div class="slim-card sub-panel">
        <template v-if="activeNode.menuType === 'C'">
          <div class="panel-head">
            <div class="panel-head-left">
              <span class="panel-bar" />
              <span class="panel-title">按钮权限</span>
            </div>
            <el-button v-perm="'sys:menu:add'" type="primary" @click="emit('create', activeNode, 'F')">
              + 新增按钮
            </el-button>
          </div>
          <div class="table-body">
            <el-table
              v-if="activeButtons.length"
              :data="activeButtons"
              height="100%"
              stripe
              style="width: 100%"
            >
              <el-table-column prop="menuName" label="按钮名称" min-width="160">
                <template #default="{ row }">
                  <strong>{{ row.menuName }}</strong>
                </template>
              </el-table-column>
              <el-table-column prop="permCode" label="权限标识" min-width="220">
                <template #default="{ row }">
                  <span class="slim-mono perm-text">{{ row.permCode || '-' }}</span>
                </template>
              </el-table-column>
              <el-table-column prop="sortNo" label="排序" width="90" align="center" />
              <el-table-column label="状态" width="95" align="center">
                <template #default="{ row }">
                  <el-tag :type="row.disabled ? 'danger' : 'success'" effect="light">
                    {{ row.disabled ? '停用' : '正常' }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="140" fixed="right">
                <template #default="{ row }">
                  <el-button v-perm="'sys:menu:edit'" link type="primary" @click="emit('edit', row)">
                    编辑
                  </el-button>
                  <el-button v-perm="'sys:menu:delete'" link type="danger" @click="emit('delete', row)">
                    删除
                  </el-button>
                </template>
              </el-table-column>
            </el-table>
            <div v-else class="empty-holder">
              <el-empty :image-size="68" description="当前页面暂未配置按钮级权限">
                <el-button
                  v-perm="'sys:menu:add'"
                  type="primary"
                  plain
                  @click="emit('create', activeNode, 'F')"
                >
                  + 新增按钮权限
                </el-button>
              </el-empty>
            </div>
          </div>
        </template>

        <template v-else>
          <div class="panel-head">
            <div class="panel-head-left">
              <span class="panel-bar" />
              <span class="panel-title">下属子菜单</span>
            </div>
            <el-button v-perm="'sys:menu:add'" type="primary" @click="emit('create', activeNode, 'C')">
              + 新增子菜单
            </el-button>
          </div>
          <div class="table-body">
            <el-table
              v-if="activeSubMenus.length"
              :data="activeSubMenus"
              height="100%"
              stripe
              style="width: 100%"
            >
              <el-table-column prop="menuName" label="菜单名称" min-width="170">
                <template #default="{ row }">
                  <div class="sub-name-cell" @click="emit('select-node', row.id)">
                    <el-icon class="sub-icon"><component :is="row.icon || 'Document'" /></el-icon>
                    <strong>{{ row.menuName }}</strong>
                  </div>
                </template>
              </el-table-column>
              <el-table-column prop="path" label="路由地址" min-width="180">
                <template #default="{ row }">
                  <span class="slim-mono">{{ row.path || '-' }}</span>
                </template>
              </el-table-column>
              <el-table-column prop="permCode" label="权限标识" min-width="170">
                <template #default="{ row }">
                  <span class="slim-mono perm-text">{{ row.permCode || '-' }}</span>
                </template>
              </el-table-column>
              <el-table-column label="按钮权限" width="100" align="center">
                <template #default="{ row }">
                  <el-button link type="primary" @click="emit('select-node', row.id)">
                    <span class="slim-mono">{{ row.buttonCount }}</span>
                    项
                  </el-button>
                </template>
              </el-table-column>
              <el-table-column prop="sortNo" label="排序" width="80" align="center" />
              <el-table-column label="状态" width="90" align="center">
                <template #default="{ row }">
                  <el-tag :type="row.disabled ? 'danger' : 'success'" effect="light">
                    {{ row.disabled ? '停用' : '正常' }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="190" fixed="right">
                <template #default="{ row }">
                  <el-button link type="primary" @click="emit('select-node', row.id)">管理按钮</el-button>
                  <el-button v-perm="'sys:menu:edit'" link type="primary" @click="emit('edit', row)">
                    编辑
                  </el-button>
                  <el-button v-perm="'sys:menu:delete'" link type="danger" @click="emit('delete', row)">
                    删除
                  </el-button>
                </template>
              </el-table-column>
            </el-table>
            <div v-else class="empty-holder">
              <el-empty :image-size="68" description="当前目录下暂无子菜单">
                <el-button
                  v-perm="'sys:menu:add'"
                  type="primary"
                  plain
                  @click="emit('create', activeNode, 'C')"
                >
                  + 新增子菜单
                </el-button>
              </el-empty>
            </div>
          </div>
        </template>
      </div>
    </template>

    <div v-else class="slim-card empty-holder full-empty">
      <el-empty description="请从左侧选择目录或菜单，或新增顶级菜单">
        <el-button v-perm="'sys:menu:add'" type="primary" @click="emit('create-root')">
          + 新增顶级菜单
        </el-button>
      </el-empty>
    </div>
  </section>
</template>

<style lang="scss" scoped>
.right-col {
  min-width: 0;
  min-height: 0;
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.detail-card {
  flex-shrink: 0;
  padding: 16px 20px;
}
.detail-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px;
  padding-bottom: 14px;
  border-bottom: 1px solid var(--slim-border);
}
.detail-title-row {
  display: flex;
  align-items: center;
  gap: 9px;
  flex-wrap: wrap;
}
.detail-icon-box {
  width: 32px;
  height: 32px;
  border-radius: var(--slim-radius);
  background: var(--slim-primary-soft);
  color: var(--slim-primary);
  display: inline-flex;
  align-items: center;
  justify-content: center;
}
.detail-name {
  font-size: 16px;
  font-weight: 700;
  color: var(--slim-text-primary);
}
.detail-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}
.meta-strip {
  padding-top: 14px;
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px 20px;
}
.meta-item {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
}
.meta-label {
  font-size: 12px;
  color: var(--slim-text-muted);
}
.meta-value {
  font-size: 13.5px;
  color: var(--slim-text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.sub-panel {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
.panel-head {
  flex-shrink: 0;
  padding: 12px 18px;
  border-bottom: 1px solid var(--slim-border);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}
.panel-head-left {
  display: flex;
  align-items: center;
  gap: 9px;
}
.panel-bar {
  width: 3px;
  height: 14px;
  border-radius: 2px;
  background: var(--slim-primary);
}
.panel-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--slim-text-primary);
}
.table-body {
  flex: 1;
  min-height: 0;
  overflow: hidden;
}
.perm-text {
  color: var(--slim-text-secondary);
}
.sub-name-cell {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  cursor: pointer;
  color: var(--slim-text-primary);
}
.sub-name-cell:hover {
  color: var(--slim-primary);
}
.sub-icon {
  color: var(--slim-text-muted);
}
.empty-holder {
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
}
.full-empty {
  flex: 1;
}

@media (max-width: 1080px) {
  .meta-strip {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
