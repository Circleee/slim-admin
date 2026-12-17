<script setup lang="ts">
import { computed } from 'vue'
import { Handle, Position } from '@vue-flow/core'
import type { FlowGraphNode, NodeHighlight } from '@/api/flow'
import { useDictStore } from '@/stores/dict'

const props = defineProps<{
  id: string
  data: {
    raw: FlowGraphNode
    readonly?: boolean
    isError?: boolean
    track?: NodeHighlight
    onDelete?: (code: string) => void
  }
  selected?: boolean
}>()

const dictStore = useDictStore()
const node = computed(() => props.data.raw)
const track = computed(() => props.data.track)

function formatRoleNames(roleIds?: string[]): string {
  if (!roleIds?.length) return ''
  return roleIds.map((id) => dictStore.getLabel('dyn_role_list', id, id)).join('、')
}

const summaryText = computed(() => {
  const n = node.value
  if (n.type === 'START') return '流程起点 · 发起审批'
  if (n.type === 'END') return '审批流程结束'
  if (n.type === 'GATEWAY_EXCLUSIVE') return '按条件路由到不同分支'
  if (n.type === 'GATEWAY_PARALLEL') return '多分支并行执行 / 汇聚'
  if (n.type === 'CC') {
    const cnt = n.ccRules?.length || 0
    if (!cnt) return '点击配置抄送人'
    const first = n.ccRules![0]
    const roleNames = formatRoleNames(first.roleIds)
    if (first.type === 'ROLE' && roleNames) {
      return `抄送角色：${roleNames}${cnt > 1 ? ` 等${cnt}条` : ''}`
    }
    return `已配 ${cnt} 条抄送规则`
  }
  const modeLabel =
    n.approveMode === 'AND'
      ? '会签(全票)'
      : n.approveMode === 'RATIO'
        ? `票签(${n.passRatio || 100}%)`
        : '或签'
  const cnt = n.approverRules?.length || 0
  if (!cnt) return '点击配置审批人'
  const typeMap: Record<string, string> = {
    USER: '指定成员',
    ROLE: '指定角色',
    ORG: '指定机构',
    STARTER: '发起人本人',
    STARTER_ORG: '发起人部门',
    PREV_ORG: '上一节点部门',
    VAR_USER: '变量指定',
    SELF_SELECT: '手动自选'
  }
  const first = n.approverRules![0]
  const baseLabel = typeMap[first.type] || first.type
  const roleNames = formatRoleNames(first.roleIds)
  const detail =
    first.type === 'ROLE' && roleNames
      ? `角色：${roleNames}`
      : roleNames
        ? `${baseLabel}（${roleNames}）`
        : baseLabel
  return `${modeLabel} · ${detail}${cnt > 1 ? ` 等${cnt}条` : ''}`
})

const enabledActionBadges = computed<string[]>(() => {
  if (node.value.type !== 'APPROVE') return []
  const btns = node.value.buttons || []
  const labelMap: Record<string, string> = {
    RETURN: '可退回',
    TRANSFER: '可转办',
    ADD_SIGN: '可加签',
    REJECT_END: '可拒止',
    AGREE_END: '可办结'
  }
  return btns.filter((b) => b.visible && labelMap[b.code]).map((b) => labelMap[b.code])
})

function statusLabel(s?: string): string {
  if (s === 'DONE') return '已完成'
  if (s === 'ACTIVE') return '审批中'
  if (s === 'REJECTED') return '已驳回'
  return ''
}
</script>

<template>
  <el-tooltip
    :disabled="!data.readonly || !track"
    placement="right"
    :content="
      track
        ? `${statusLabel(track.status)}${track.assignees?.length ? ' · 办理人：' + track.assignees.join('、') : ''}${track.lastComment ? ' · 意见：' + track.lastComment : ''}${track.lastTime ? ' · ' + track.lastTime : ''}`
        : ''
    "
  >
    <div
      class="vf-node"
      :class="[
        `type-${node.type.toLowerCase()}`,
        {
          'is-selected': selected && !data.readonly,
          'is-error': data.isError,
          'track-done': track?.status === 'DONE',
          'track-active': track?.status === 'ACTIVE',
          'track-rejected': track?.status === 'REJECTED'
        }
      ]"
    >
      <!-- 标准方向锚点：top=target, bottom=source 在前，配合 ConnectionMode.Loose 也支持侧向自由连线 -->
      <Handle
        v-if="node.type !== 'START'"
        id="top"
        type="target"
        :position="Position.Top"
        class="vf-handle"
      />
      <Handle
        v-if="node.type !== 'END'"
        id="bottom"
        type="source"
        :position="Position.Bottom"
        class="vf-handle"
      />
      <Handle
        v-if="node.type !== 'START' && node.type !== 'END'"
        id="left"
        type="target"
        :position="Position.Left"
        class="vf-handle vf-handle-side"
      />
      <Handle
        v-if="node.type !== 'START' && node.type !== 'END'"
        id="right"
        type="source"
        :position="Position.Right"
        class="vf-handle vf-handle-side"
      />

      <div class="vf-head">
        <span class="vf-title">{{ node.nodeName }}</span>
        <span v-if="data.readonly && track" class="vf-badge" :class="`b-${track.status.toLowerCase()}`">
          {{ statusLabel(track.status) }}
        </span>
        <button
          v-if="!data.readonly && node.type !== 'START'"
          type="button"
          class="vf-del nodrag"
          title="删除节点"
          @click.stop="data.onDelete?.(node.nodeCode)"
        >
          ×
        </button>
      </div>

      <div v-if="node.type !== 'END'" class="vf-body">
        <template v-if="data.readonly && track && track.assignees?.length">
          <div>办理人：{{ track.assignees.join('、') }}</div>
          <div v-if="track.lastComment" class="vf-comment">{{ track.lastComment }}</div>
        </template>
        <template v-else>
          <div>{{ summaryText }}</div>
          <div v-if="!data.readonly && enabledActionBadges.length" class="vf-action-chips">
            <span v-for="b in enabledActionBadges" :key="b" class="vf-chip">{{ b }}</span>
          </div>
        </template>
      </div>
    </div>
  </el-tooltip>
</template>

<style lang="scss" scoped>
.vf-node {
  width: 220px;
  background: var(--slim-bg-surface);
  border: 1.5px solid var(--slim-border);
  border-radius: var(--slim-radius);
  box-shadow: 0 3px 10px rgba(15, 23, 42, 0.06);
  overflow: visible;
  transition:
    box-shadow 0.15s ease,
    border-color 0.15s ease;
  font-family: 'Microsoft YaHei', '微软雅黑', sans-serif;
  user-select: none;
}

.vf-node:hover {
  border-color: var(--slim-primary);
  box-shadow: 0 6px 16px rgba(15, 23, 42, 0.1);
}

.vf-node.is-selected {
  border-color: var(--slim-primary);
  box-shadow: 0 0 0 3px var(--slim-primary-soft);
}

.vf-node.is-error {
  border-color: #ef4444;
  box-shadow: 0 0 0 3px rgba(239, 68, 68, 0.18);
}

.vf-node.track-done {
  border-color: #16a34a;
}
.vf-node.track-active {
  border-color: var(--slim-primary);
  box-shadow: 0 0 0 4px var(--slim-primary-soft);
}
.vf-node.track-rejected {
  border-color: #ef4444;
}

.vf-head {
  padding: 8px 12px;
  border-radius: calc(var(--slim-radius) - 1px) calc(var(--slim-radius) - 1px) 0 0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  font-size: 13.5px;
  font-weight: 600;
  color: #ffffff;
}

.type-start .vf-head {
  background: #334155;
}
.type-approve .vf-head {
  background: var(--slim-primary);
}
.type-cc .vf-head {
  background: #0d9488;
}
.type-gateway_exclusive .vf-head {
  background: #d97706;
}
.type-gateway_parallel .vf-head {
  background: #6366f1;
}
.type-end {
  width: 220px;
  border-radius: 999px;
}
.type-end .vf-head {
  background: #475569;
  border-radius: 999px;
  justify-content: center;
}

.vf-title {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.vf-body {
  padding: 10px 12px;
  font-size: 12.5px;
  color: var(--slim-text-secondary);
  line-height: 1.5;
}

.vf-comment {
  margin-top: 3px;
  font-size: 12px;
  color: var(--slim-text-muted);
}

.vf-action-chips {
  margin-top: 7px;
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}

.vf-chip {
  font-size: 11px;
  line-height: 1.4;
  padding: 1px 6px;
  border-radius: 4px;
  background: var(--slim-bg-subtle);
  border: 1px solid var(--slim-border);
  color: var(--slim-text-muted);
}

.vf-del {
  border: none;
  background: transparent;
  color: inherit;
  font-size: 16px;
  line-height: 1;
  cursor: pointer;
  opacity: 0.8;
  padding: 0 2px;
}
.vf-del:hover {
  opacity: 1;
}

.vf-badge {
  font-size: 11px;
  padding: 1px 7px;
  border-radius: 999px;
  color: #fff;
  flex-shrink: 0;
}
.b-done {
  background: #16a34a;
}
.b-active {
  background: #f59e0b;
}
.b-rejected {
  background: #ef4444;
}

.vf-handle {
  width: 10px !important;
  height: 10px !important;
  background: var(--slim-bg-surface) !important;
  border: 2px solid var(--slim-primary) !important;
}

.vf-handle-side {
  opacity: 0.45;
}
.vf-node:hover .vf-handle-side {
  opacity: 1;
}
</style>
