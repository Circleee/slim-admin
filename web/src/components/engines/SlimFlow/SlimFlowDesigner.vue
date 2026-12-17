<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import {
  ConnectionMode,
  MarkerType,
  VueFlow,
  useVueFlow,
  type Connection,
  type Edge,
  type EdgeMouseEvent,
  type Node,
  type NodeDragEvent,
  type NodeMouseEvent
} from '@vue-flow/core'
import { Background } from '@vue-flow/background'
import { Controls } from '@vue-flow/controls'
import { MiniMap } from '@vue-flow/minimap'
import '@vue-flow/core/dist/style.css'
import '@vue-flow/core/dist/theme-default.css'
import '@vue-flow/controls/dist/style.css'
import '@vue-flow/minimap/dist/style.css'
import {
  createDefaultButtons,
  ensureGraphModel,
  genNodeCode,
  validateFlowTreeApi,
  type FlowGraphEdge,
  type FlowGraphNode,
  type FlowTreeNode,
  type FlowValidationError,
  type FlowVarSchema,
  type NodeHighlight
} from '@/api/flow'
import FlowCanvasNode from './FlowCanvasNode.vue'
import FlowEdgeDrawer from './FlowEdgeDrawer.vue'
import FlowNodeDrawer from './FlowNodeDrawer.vue'

const props = withDefaults(
  defineProps<{
    modelValue?: FlowTreeNode | null
    variables?: FlowVarSchema[]
    readonly?: boolean
    highlightMap?: Record<string, NodeHighlight>
    returnArcs?: Array<{ id: string; source: string; target: string; label?: string }>
    height?: string
    showToolbar?: boolean
    showActions?: boolean
    saving?: boolean
    publishing?: boolean
  }>(),
  {
    modelValue: null,
    variables: () => [],
    readonly: false,
    height: '100%',
    showToolbar: true,
    showActions: true,
    saving: false,
    publishing: false
  }
)

const emit = defineEmits<{
  (e: 'update:modelValue', val: FlowTreeNode): void
  (e: 'save', tree: FlowTreeNode): void
  (e: 'publish', tree: FlowTreeNode): void
  (e: 'validate-error', errors: FlowValidationError[]): void
}>()

const { fitView, screenToFlowCoordinate } = useVueFlow()

const graphNodes = ref<FlowGraphNode[]>([])
const graphEdges = ref<FlowGraphEdge[]>([])
const validationErrors = ref<FlowValidationError[]>([])

const selectedNode = ref<FlowGraphNode | null>(null)
const nodeDrawer = ref(false)
const selectedEdge = ref<FlowGraphEdge | null>(null)
const edgeDrawer = ref(false)

const errorCodes = computed(() => new Set(validationErrors.value.map((e) => e.nodeCode).filter(Boolean)))

const PALETTE_ITEMS: Array<{
  type: FlowGraphNode['type']
  label: string
  desc: string
  color: string
}> = [
  { type: 'APPROVE', label: '审批节点', desc: '单人/或签/会签', color: 'var(--slim-primary)' },
  { type: 'CC', label: '抄送节点', desc: '自动抄送并通知', color: '#0d9488' },
  { type: 'GATEWAY_EXCLUSIVE', label: '条件网关', desc: '按变量路由分支', color: '#d97706' },
  { type: 'GATEWAY_PARALLEL', label: '并行网关', desc: '并行分叉或汇聚', color: '#6366f1' },
  { type: 'END', label: '结束节点', desc: '审批流办结终点', color: '#475569' }
]

const OP_SYMBOL: Record<string, string> = {
  EQ: '=',
  NEQ: '≠',
  GT: '>',
  GTE: '≥',
  LT: '<',
  LTE: '≤',
  CONTAINS: '包含',
  IN: '属于',
  NOT_IN: '不属于',
  IS_EMPTY: '为空',
  IS_NOT_EMPTY: '非空'
}

function formatEdgeLabel(edge: FlowGraphEdge): string {
  const src = graphNodes.value.find((n) => n.nodeCode === edge.source)
  if (src?.type === 'GATEWAY_EXCLUSIVE') {
    if (edge.isDefault) return edge.label || '默认分支'
    const first = edge.condition?.rules?.[0]
    if (first) {
      const sym = OP_SYMBOL[first.op] || first.op
      const val = first.op === 'IS_EMPTY' || first.op === 'IS_NOT_EMPTY' ? '' : ` ${first.value ?? ''}`
      return edge.label || `${first.field} ${sym}${val}`
    }
  }
  return edge.label || ''
}

function hydrateFromModel(raw: FlowTreeNode | null | undefined) {
  const normalized = ensureGraphModel(raw)
  graphNodes.value = JSON.parse(JSON.stringify(normalized.graphNodes || []))
  graphEdges.value = JSON.parse(JSON.stringify(normalized.graphEdges || []))
  void nextTick(() => {
    setTimeout(() => void fitView({ padding: 0.2, maxZoom: 1 }), 40)
  })
}

watch(
  () => props.modelValue,
  (val) => {
    hydrateFromModel(val)
  },
  { immediate: true }
)

function buildExportModel(): FlowTreeNode {
  return {
    nodeCode: 'start',
    nodeName: graphNodes.value.find((n) => n.type === 'START')?.nodeName || '发起申请',
    type: 'START',
    mode: 'GRAPH',
    graphNodes: JSON.parse(JSON.stringify(graphNodes.value)),
    graphEdges: JSON.parse(JSON.stringify(graphEdges.value))
  }
}

function emitModel() {
  validationErrors.value = []
  emit('update:modelValue', buildExportModel())
}

// Vue Flow 响应式节点与连线数组
const vfNodes = computed<Node[]>(() =>
  graphNodes.value.map((gn) => ({
    id: gn.nodeCode,
    type: 'slim-flow-node',
    position: { x: gn.x, y: gn.y },
    draggable: !props.readonly,
    selectable: !props.readonly,
    data: {
      raw: gn,
      readonly: props.readonly,
      isError: errorCodes.value.has(gn.nodeCode),
      track: props.highlightMap?.[gn.nodeCode],
      onDelete: handleDeleteNode
    }
  }))
)

const vfEdges = computed<Edge[]>(() => {
  const normalEdges: Edge[] = graphEdges.value.map((ge) => {
    const srcTrack = props.highlightMap?.[ge.source]
    const tgtTrack = props.highlightMap?.[ge.target]
    const isActiveEdge = Boolean(
      props.readonly &&
      srcTrack?.status === 'DONE' &&
      (tgtTrack?.status === 'ACTIVE' || tgtTrack?.status === 'DONE')
    )
    return {
      id: ge.id,
      source: ge.source,
      target: ge.target,
      sourceHandle: ge.sourceHandle || 'bottom',
      targetHandle: ge.targetHandle || 'top',
      type: 'smoothstep',
      pathOptions: { borderRadius: 12, offset: 26 },
      label: formatEdgeLabel(ge),
      animated: Boolean(props.readonly && tgtTrack?.status === 'ACTIVE'),
      markerEnd: {
        type: MarkerType.ArrowClosed,
        color: isActiveEdge ? '#16a34a' : '#94a3b8'
      },
      style: {
        stroke: isActiveEdge ? '#16a34a' : '#94a3b8',
        strokeWidth: isActiveEdge ? 2.4 : 1.8
      },
      labelBgStyle: {
        fill: 'var(--slim-bg-surface)',
        fillOpacity: 0.94
      },
      labelStyle: {
        fill: 'var(--slim-text-secondary)',
        fontSize: '12px',
        fontWeight: 500
      }
    }
  })

  if (props.readonly && props.returnArcs?.length) {
    const nodeCodeSet = new Set(graphNodes.value.map((n) => n.nodeCode))
    for (const arc of props.returnArcs) {
      if (!nodeCodeSet.has(arc.source) || !nodeCodeSet.has(arc.target) || arc.source === arc.target) continue
      normalEdges.push({
        id: `ret_${arc.id}`,
        source: arc.source,
        target: arc.target,
        sourceHandle: 'left',
        targetHandle: 'left',
        type: 'smoothstep',
        pathOptions: { borderRadius: 14, offset: 48 },
        label: arc.label || '退回',
        animated: true,
        markerEnd: {
          type: MarkerType.ArrowClosed,
          color: '#ef4444'
        },
        style: {
          stroke: '#ef4444',
          strokeWidth: 2,
          strokeDasharray: '6 4'
        },
        labelBgStyle: {
          fill: '#fef2f2',
          fillOpacity: 0.95
        },
        labelStyle: {
          fill: '#dc2626',
          fontSize: '12px',
          fontWeight: 600
        }
      })
    }
  }

  return normalEdges
})

const isSelectedEdgeFromGateway = computed(() => {
  if (!selectedEdge.value) return false
  const src = graphNodes.value.find((n) => n.nodeCode === selectedEdge.value!.source)
  return src?.type === 'GATEWAY_EXCLUSIVE'
})

// ===== 拖拽新增 / 连线 / 移动 / 删除 =====

function createNodeInstance(type: FlowGraphNode['type'], x: number, y: number): FlowGraphNode {
  if (type === 'APPROVE') {
    return {
      nodeCode: genNodeCode('n_apr'),
      nodeName: '审批节点',
      type: 'APPROVE',
      x,
      y,
      approveMode: 'OR',
      passRatio: 100,
      selectMode: 'AUTO',
      emptyStrategy: 'ADMIN_FALLBACK',
      fallbackUserIds: [],
      autoSkipSameApprover: false,
      approverRules: [{ op: 'OR', type: 'ROLE', roleIds: ['1'] }],
      buttons: createDefaultButtons(),
      fieldPerms: {}
    }
  }
  if (type === 'CC') {
    return {
      nodeCode: genNodeCode('n_cc'),
      nodeName: '抄送节点',
      type: 'CC',
      x,
      y,
      ccRules: [{ op: 'OR', type: 'USER', userIds: ['10001'] }],
      sendNotice: true
    }
  }
  if (type === 'GATEWAY_EXCLUSIVE') {
    return { nodeCode: genNodeCode('gw_xor'), nodeName: '条件分支', type: 'GATEWAY_EXCLUSIVE', x, y }
  }
  if (type === 'GATEWAY_PARALLEL') {
    return { nodeCode: genNodeCode('gw_par'), nodeName: '并行网关', type: 'GATEWAY_PARALLEL', x, y }
  }
  return { nodeCode: genNodeCode('end'), nodeName: '流程结束', type: 'END', x, y }
}

function onPaletteDragStart(e: DragEvent, type: FlowGraphNode['type']) {
  if (!e.dataTransfer) return
  e.dataTransfer.setData('application/slim-flow-node', type)
  e.dataTransfer.effectAllowed = 'move'
}

function onCanvasDragOver(e: DragEvent) {
  e.preventDefault()
  if (e.dataTransfer) e.dataTransfer.dropEffect = 'move'
}

function onCanvasDrop(e: DragEvent) {
  if (props.readonly) return
  const type = e.dataTransfer?.getData('application/slim-flow-node') as FlowGraphNode['type'] | ''
  if (!type) return
  const pos = screenToFlowCoordinate({ x: e.clientX, y: e.clientY })
  const created = createNodeInstance(type, Math.round(pos.x - 105), Math.round(pos.y - 32))
  graphNodes.value.push(created)
  emitModel()
}

function addNodeByClick(type: FlowGraphNode['type']) {
  if (props.readonly) return
  const maxY = graphNodes.value.reduce((acc, n) => Math.max(acc, n.y), 40)
  const created = createNodeInstance(type, 340 + (graphNodes.value.length % 3) * 40, maxY + 110)
  graphNodes.value.push(created)
  emitModel()
}

function onNodeDragStop(evt: NodeDragEvent) {
  if (props.readonly) return
  const target = graphNodes.value.find((n) => n.nodeCode === evt.node.id)
  if (target) {
    target.x = Math.round(evt.node.position.x)
    target.y = Math.round(evt.node.position.y)
    emitModel()
  }
}

function onConnect(conn: Connection) {
  if (props.readonly || !conn.source || !conn.target) return
  if (conn.source === conn.target) {
    ElMessage.warning('不能将节点连接到自身')
    return
  }
  const exists = graphEdges.value.some((e) => e.source === conn.source && e.target === conn.target)
  if (exists) {
    ElMessage.warning('这两个节点之间已存在连线')
    return
  }
  const srcNode = graphNodes.value.find((n) => n.nodeCode === conn.source)
  const tgtNode = graphNodes.value.find((n) => n.nodeCode === conn.target)
  if (srcNode?.type === 'END') {
    ElMessage.warning('结束节点不允许再连出下游连线')
    return
  }
  if (tgtNode?.type === 'START') {
    ElMessage.warning('不能将连线连回开始节点')
    return
  }
  const siblingCount = graphEdges.value.filter((e) => e.source === conn.source).length
  const isGw = srcNode?.type === 'GATEWAY_EXCLUSIVE'
  const newEdge: FlowGraphEdge = {
    id: genNodeCode('e'),
    source: conn.source,
    target: conn.target,
    sourceHandle: conn.sourceHandle || 'bottom',
    targetHandle: conn.targetHandle || 'top',
    label: isGw ? (siblingCount === 0 ? '条件 1' : '其他情况（默认）') : '',
    priority: siblingCount + 1,
    isDefault:
      isGw && siblingCount > 0 && !graphEdges.value.some((e) => e.source === conn.source && e.isDefault),
    condition: isGw
      ? { logic: 'AND', rules: [{ field: props.variables?.[0]?.key || 'days', op: 'GT', value: 3 }] }
      : undefined
  }
  graphEdges.value.push(newEdge)
  emitModel()
}

function onNodeClick(evt: NodeMouseEvent) {
  if (props.readonly) return
  const found = graphNodes.value.find((n) => n.nodeCode === evt.node.id)
  if (!found || found.type === 'END') return
  selectedNode.value = found
  nodeDrawer.value = true
}

function onEdgeClick(evt: EdgeMouseEvent) {
  if (props.readonly) return
  const found = graphEdges.value.find((e) => e.id === evt.edge.id)
  if (!found) return
  selectedEdge.value = found
  edgeDrawer.value = true
}

function handleDeleteNode(code: string) {
  if (props.readonly) return
  const target = graphNodes.value.find((n) => n.nodeCode === code)
  if (!target || target.type === 'START') return
  graphNodes.value = graphNodes.value.filter((n) => n.nodeCode !== code)
  graphEdges.value = graphEdges.value.filter((e) => e.source !== code && e.target !== code)
  emitModel()
}

function handleSaveEdge(updated: FlowGraphEdge) {
  const idx = graphEdges.value.findIndex((e) => e.id === updated.id)
  if (idx >= 0) {
    // 若设为默认分支，自动取消同网关其他默认分支
    if (updated.isDefault) {
      graphEdges.value.forEach((e) => {
        if (e.source === updated.source && e.id !== updated.id) e.isDefault = false
      })
    }
    graphEdges.value[idx] = updated
    emitModel()
  }
}

function handleDeleteEdge(edgeId: string) {
  graphEdges.value = graphEdges.value.filter((e) => e.id !== edgeId)
  emitModel()
}

// 一键分层自动排版（按最长路径分层，避免跨层汇聚节点挤在同一行）
function autoLayout() {
  const nodes = graphNodes.value
  const edges = graphEdges.value
  if (!nodes.length) return
  const start = nodes.find((n) => n.type === 'START') || nodes[0]
  const depth = new Map<string, number>()
  depth.set(start.nodeCode, 0)
  // 最长路径松弛，确保汇聚节点始终排在所有上游分支之下
  for (let round = 0; round < nodes.length; round++) {
    let changed = false
    for (const e of edges) {
      const sd = depth.get(e.source)
      if (sd === undefined) continue
      const nextD = sd + 1
      if (nextD > (depth.get(e.target) ?? -1) && nextD <= nodes.length) {
        depth.set(e.target, nextD)
        changed = true
      }
    }
    if (!changed) break
  }
  let maxDepth = 0
  depth.forEach((v) => {
    if (v > maxDepth) maxDepth = v
  })
  nodes.forEach((n) => {
    if (!depth.has(n.nodeCode)) {
      maxDepth += 1
      depth.set(n.nodeCode, maxDepth)
    }
  })
  const byLayer = new Map<number, FlowGraphNode[]>()
  for (const n of nodes) {
    const lv = depth.get(n.nodeCode) || 0
    if (!byLayer.has(lv)) byLayer.set(lv, [])
    byLayer.get(lv)!.push(n)
  }
  byLayer.forEach((layerNodes, lv) => {
    const spacing = 300
    layerNodes.forEach((n, idx) => {
      n.x = Math.round(360 + (idx - (layerNodes.length - 1) / 2) * spacing)
      n.y = 40 + lv * 175
    })
  })
  // 按相对位置自动优化连线锚点，消除绕线重叠
  for (const e of edges) {
    const sd = depth.get(e.source) ?? 0
    const td = depth.get(e.target) ?? 0
    if (td - sd > 1) {
      e.sourceHandle = 'right'
      e.targetHandle = 'right'
    } else if (td === sd) {
      const sn = nodes.find((n) => n.nodeCode === e.source)
      const tn = nodes.find((n) => n.nodeCode === e.target)
      if (sn && tn && tn.x >= sn.x) {
        e.sourceHandle = 'right'
        e.targetHandle = 'left'
      } else {
        e.sourceHandle = 'left'
        e.targetHandle = 'right'
      }
    } else {
      e.sourceHandle = 'bottom'
      e.targetHandle = 'top'
    }
  }
  emitModel()
  void nextTick(() => void fitView({ padding: 0.2, maxZoom: 1 }))
}

async function runValidate(showSuccess = true): Promise<FlowValidationError[]> {
  const model = buildExportModel()
  try {
    const errors = await validateFlowTreeApi(model)
    validationErrors.value = errors
    if (errors.length) {
      emit('validate-error', errors)
      ElMessage.warning(`发现 ${errors.length} 处流程配置问题，请检查标红节点`)
    } else if (showSuccess) {
      ElMessage.success('流程设计校验通过')
    }
    return errors
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '校验失败')
    return [{ nodeCode: 'root', nodeName: '流程', message: '校验请求异常' }]
  }
}

function handleSave() {
  const model = buildExportModel()
  emit('update:modelValue', model)
  emit('save', model)
}

async function handlePublish() {
  const errors = await runValidate(false)
  if (errors.length) return
  const model = buildExportModel()
  emit('update:modelValue', model)
  emit('publish', model)
}

defineExpose({
  validate: (showSuccess = false) => runValidate(showSuccess),
  resetZoom: () => void fitView({ padding: 0.2, maxZoom: 1 })
})
</script>

<template>
  <div class="slim-flow-designer" :style="{ height }">
    <div v-if="showToolbar" class="designer-bar">
      <div class="bar-left">
        <el-button v-if="!readonly" @click="autoLayout">一键排版</el-button>
        <el-button @click="() => fitView({ padding: 0.2, maxZoom: 1 })">适配画布</el-button>
        <div v-if="readonly" class="legend-strip">
          <span class="leg">
            <i class="lg-dot lg-done" />
            已完成
          </span>
          <span class="leg">
            <i class="lg-dot lg-active" />
            审批中
          </span>
          <span class="leg">
            <i class="lg-dot lg-rejected" />
            已驳回 / 红色虚线为退回轨迹
          </span>
        </div>
        <span v-else class="designer-tip">
          从左侧拖入节点到画布 · 拖拽节点圆点拉线连接 · 点击节点或连线配置审批人与条件
        </span>
      </div>
      <div v-if="!readonly && showActions" class="bar-right">
        <el-button @click="runValidate(true)">合法性校验</el-button>
        <el-button type="primary" plain :loading="saving" @click="handleSave">保存</el-button>
        <el-button type="primary" :loading="publishing" @click="handlePublish">发布版本</el-button>
      </div>
    </div>

    <div v-if="validationErrors.length && !readonly" class="error-banner">
      <strong>发现 {{ validationErrors.length }} 处待修复项：</strong>
      <span v-for="(err, i) in validationErrors" :key="i" class="err-chip">
        [{{ err.nodeName || err.nodeCode }}] {{ err.message }}
      </span>
    </div>

    <div class="designer-body">
      <!-- 左侧节点组件库 -->
      <aside v-if="!readonly" class="node-palette">
        <div class="palette-title">流程节点库</div>
        <div class="palette-list">
          <div
            v-for="item in PALETTE_ITEMS"
            :key="item.type"
            class="palette-item"
            draggable="true"
            @dragstart="(e) => onPaletteDragStart(e, item.type)"
            @click="addNodeByClick(item.type)"
          >
            <span class="p-dot" :style="{ background: item.color }" />
            <div class="p-meta">
              <div class="p-name">{{ item.label }}</div>
              <div class="p-desc">{{ item.desc }}</div>
            </div>
          </div>
        </div>
        <div class="palette-hint">支持直接拖拽至右侧画布，或单击快速追加到画布下方。</div>
      </aside>

      <!-- 右侧自由拖拽连线画布 -->
      <div class="canvas-wrap" @dragover="onCanvasDragOver" @drop="onCanvasDrop">
        <VueFlow
          :nodes="vfNodes"
          :edges="vfEdges"
          :connection-mode="ConnectionMode.Loose"
          :nodes-draggable="!readonly"
          :nodes-connectable="!readonly"
          :elements-selectable="!readonly"
          :snap-to-grid="true"
          :snap-grid="[15, 15]"
          :min-zoom="0.35"
          :max-zoom="1.8"
          fit-view-on-init
          @node-drag-stop="onNodeDragStop"
          @connect="onConnect"
          @node-click="onNodeClick"
          @edge-click="onEdgeClick"
        >
          <template #node-slim-flow-node="nodeProps">
            <FlowCanvasNode v-bind="nodeProps" />
          </template>
          <Background pattern-color="#cbd5e1" :gap="20" />
          <Controls position="bottom-left" />
          <MiniMap v-if="!readonly" position="bottom-right" pannable zoomable />
        </VueFlow>
      </div>
    </div>

    <FlowNodeDrawer
      v-if="!readonly"
      v-model="nodeDrawer"
      :node="selectedNode"
      :variables="variables"
      @saved="emitModel"
    />

    <FlowEdgeDrawer
      v-if="!readonly"
      v-model="edgeDrawer"
      :edge="selectedEdge"
      :is-gateway-edge="isSelectedEdgeFromGateway"
      :variables="variables"
      @saved="handleSaveEdge"
      @delete="handleDeleteEdge"
    />
  </div>
</template>

<style lang="scss" scoped>
.slim-flow-designer {
  display: flex;
  flex-direction: column;
  min-height: 400px;
  border: 1px solid var(--slim-border);
  border-radius: var(--slim-radius);
  background: var(--slim-bg-canvas);
  overflow: hidden;
}

.designer-bar {
  flex-shrink: 0;
  padding: 10px 16px;
  background: var(--slim-bg-surface);
  border-bottom: 1px solid var(--slim-border);
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px;
}

.bar-left,
.bar-right {
  display: flex;
  align-items: center;
  gap: 10px;
}

.designer-tip {
  font-size: 13px;
  color: var(--slim-text-muted);
}

.legend-strip {
  display: inline-flex;
  align-items: center;
  gap: 14px;
  font-size: 13px;
  color: var(--slim-text-secondary);
}

.leg {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.lg-dot {
  width: 9px;
  height: 9px;
  border-radius: 50%;
  display: inline-block;
}
.lg-done {
  background: #16a34a;
}
.lg-active {
  background: var(--slim-primary);
}
.lg-rejected {
  background: #ef4444;
}

.error-banner {
  flex-shrink: 0;
  padding: 10px 16px;
  background: #fef2f2;
  border-bottom: 1px solid #fecaca;
  color: #b91c1c;
  font-size: 13px;
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.err-chip {
  padding: 1px 8px;
  border-radius: 4px;
  background: #ffffff;
  border: 1px solid #fecaca;
}

.designer-body {
  flex: 1;
  min-height: 0;
  display: flex;
}

.node-palette {
  width: 204px;
  flex-shrink: 0;
  background: var(--slim-bg-surface);
  border-right: 1px solid var(--slim-border);
  padding: 14px 12px;
  display: flex;
  flex-direction: column;
  gap: 10px;
  overflow-y: auto;
}

.palette-title {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--slim-text-primary);
  padding-left: 8px;
  border-left: 3px solid var(--slim-primary);
}

.palette-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.palette-item {
  padding: 10px 11px;
  border-radius: var(--slim-radius);
  border: 1px solid var(--slim-border);
  background: var(--slim-bg-subtle);
  display: flex;
  align-items: center;
  gap: 10px;
  cursor: grab;
  transition:
    border-color 0.15s ease,
    background 0.15s ease,
    transform 0.15s ease;
  user-select: none;
}

.palette-item:hover {
  border-color: var(--slim-primary);
  background: var(--slim-bg-surface);
  transform: translateY(-1px);
}

.palette-item:active {
  cursor: grabbing;
}

.p-dot {
  width: 10px;
  height: 10px;
  border-radius: 50%;
  flex-shrink: 0;
}

.p-name {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--slim-text-primary);
}

.p-desc {
  font-size: 12px;
  color: var(--slim-text-muted);
  margin-top: 2px;
}

.palette-hint {
  margin-top: auto;
  padding: 10px;
  border-radius: var(--slim-radius);
  background: var(--slim-bg-subtle);
  font-size: 12px;
  line-height: 1.5;
  color: var(--slim-text-muted);
}

.canvas-wrap {
  flex: 1;
  min-width: 0;
  height: 100%;
  position: relative;
}
</style>
