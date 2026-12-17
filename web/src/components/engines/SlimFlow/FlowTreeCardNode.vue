<script setup lang="ts">
import { computed } from 'vue'
import {
  createApproveNode,
  createCcNode,
  createConditionGroupNode,
  createParallelGroupNode,
  genNodeCode,
  type FlowTreeNode,
  type NodeHighlight
} from '@/api/flow'

defineOptions({ name: 'FlowTreeCardNode' })

const props = withDefaults(
  defineProps<{
    node: FlowTreeNode
    readonly?: boolean
    errorCodes?: Set<string>
    highlightMap?: Record<string, NodeHighlight>
    selectedCode?: string
  }>(),
  {
    readonly: false,
    selectedCode: ''
  }
)

const emit = defineEmits<{
  (e: 'select', node: FlowTreeNode): void
  (e: 'remove-self'): void
  (e: 'change'): void
}>()

const isError = computed(() => Boolean(props.errorCodes?.has(props.node.nodeCode)))
const track = computed<NodeHighlight | undefined>(() => props.highlightMap?.[props.node.nodeCode])
const isSelected = computed(() => !props.readonly && props.selectedCode === props.node.nodeCode)

const cardSummary = computed(() => {
  const n = props.node
  if (n.type === 'START') return '所有有权限的成员均可发起'
  if (n.type === 'APPROVE') {
    const modeLabel =
      n.approveMode === 'AND'
        ? '会签(全票)'
        : n.approveMode === 'RATIO'
          ? `票签(${n.passRatio || 100}%)`
          : '或签'
    const ruleCount = n.approverRules?.length || 0
    if (!ruleCount) return '请点击配置审批人规则'
    const first = n.approverRules![0]
    const typeText: Record<string, string> = {
      USER: '指定成员',
      ROLE: '指定角色',
      ORG: '指定机构',
      STARTER: '发起人本人',
      STARTER_ORG: '发起人部门',
      PREV_ORG: '上一节点部门',
      VAR_USER: '变量指定',
      SELF_SELECT: '发起人自选'
    }
    const base = typeText[first.type] || first.type
    return `${modeLabel} · ${base}${ruleCount > 1 ? ` 等 ${ruleCount} 条规则` : ''}`
  }
  if (n.type === 'CC') {
    const count = n.ccRules?.length || 0
    return count ? `已配 ${count} 条抄送规则${n.sendNotice !== false ? ' · 站内信' : ''}` : '请配置抄送人'
  }
  if (n.type === 'CONDITION_BRANCH') {
    if (n.isDefault) return '未命中其他分支时默认进入'
    const rules = n.condition?.rules || []
    if (!rules.length) return '请点击设置流转条件'
    const first = rules[0]
    return `${first.field} ${first.op} ${first.value ?? ''}${rules.length > 1 ? ` 等 ${rules.length} 项` : ''}`
  }
  if (n.type === 'PARALLEL_BRANCH') {
    return '并行执行，全部完成后汇聚'
  }
  return ''
})

function insertAfterCurrent(kind: 'APPROVE' | 'CC' | 'CONDITION_GROUP' | 'PARALLEL_GROUP') {
  if (props.readonly) return
  const oldChild = props.node.childNode || null
  let created: FlowTreeNode
  if (kind === 'APPROVE') created = createApproveNode('审批节点', oldChild)
  else if (kind === 'CC') created = createCcNode('抄送节点', oldChild)
  else if (kind === 'CONDITION_GROUP') created = createConditionGroupNode(oldChild)
  else created = createParallelGroupNode(oldChild)
  props.node.childNode = created
  emit('change')
}

function removeChild() {
  if (props.readonly || !props.node.childNode) return
  props.node.childNode = props.node.childNode.childNode || null
  emit('change')
}

function addBranch() {
  if (props.readonly) return
  const list = props.node.branches || (props.node.branches = [])
  if (props.node.type === 'CONDITION_GROUP') {
    const defaultIdx = list.findIndex((b) => b.isDefault)
    const idx = defaultIdx >= 0 ? defaultIdx : list.length
    const newBranch: FlowTreeNode = {
      nodeCode: genNodeCode('br'),
      nodeName: `条件 ${idx + 1}`,
      type: 'CONDITION_BRANCH',
      priority: idx + 1,
      isDefault: false,
      condition: { logic: 'AND', rules: [{ field: 'days', op: 'EQ', value: 1 }] },
      childNode: null
    }
    list.splice(idx, 0, newBranch)
    list.forEach((b, i) => {
      b.priority = i + 1
    })
  } else if (props.node.type === 'PARALLEL_GROUP') {
    list.push({
      nodeCode: genNodeCode('pbr'),
      nodeName: `并行分支 ${list.length + 1}`,
      type: 'PARALLEL_BRANCH',
      childNode: createApproveNode(`并行审批 ${list.length + 1}`, null)
    })
  }
  emit('change')
}

function removeBranch(index: number) {
  if (props.readonly || !props.node.branches) return
  if (props.node.branches.length <= 2) {
    // 少于 2 条分支时移除整个分支组
    emit('remove-self')
    return
  }
  props.node.branches.splice(index, 1)
  props.node.branches.forEach((b, i) => {
    b.priority = i + 1
  })
  emit('change')
}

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

function formatCondPreview(branch: FlowTreeNode): string {
  if (branch.isDefault) return '未命中其他条件时默认进入'
  const rules = branch.condition?.rules || []
  if (!rules.length) return '点击配置条件规则'
  const first = rules[0]
  const op = OP_SYMBOL[first.op] || first.op
  const valPart = first.op === 'IS_EMPTY' || first.op === 'IS_NOT_EMPTY' ? '' : ` ${first.value ?? ''}`
  return `${first.field} ${op}${valPart}${rules.length > 1 ? ` 等 ${rules.length} 项` : ''}`
}

function statusBadgeText(status?: string): string {
  if (status === 'DONE') return '已完成'
  if (status === 'ACTIVE') return '审批中'
  if (status === 'REJECTED') return '已驳回'
  return ''
}
</script>

<template>
  <!-- 1. 结束节点 -->
  <div v-if="node.type === 'END'" class="flow-end-wrap">
    <div
      class="flow-end-pill"
      :class="{
        'is-done': track?.status === 'DONE',
        'is-rejected': track?.status === 'REJECTED'
      }"
    >
      <span class="end-dot" />
      <span>{{ node.nodeName || '流程结束' }}</span>
    </div>
  </div>

  <!-- 2. 条件分支组 / 并行分支组 -->
  <div
    v-else-if="node.type === 'CONDITION_GROUP' || node.type === 'PARALLEL_GROUP'"
    class="flow-branch-group"
  >
    <div class="branch-box-wrap">
      <div class="branch-box">
        <button v-if="!readonly" type="button" class="add-branch-btn" @click="addBranch">
          + {{ node.type === 'CONDITION_GROUP' ? '添加条件' : '添加并行分支' }}
        </button>
        <div
          v-for="(branch, idx) in node.branches || []"
          :key="branch.nodeCode"
          class="branch-col"
          :class="{ 'is-first': idx === 0, 'is-last': idx === (node.branches?.length || 1) - 1 }"
        >
          <div class="top-line-cover" />
          <div class="branch-card-wrap">
            <div
              class="flow-card"
              :class="[
                node.type === 'CONDITION_GROUP' ? 'card-cond' : 'card-par',
                {
                  'is-error': errorCodes?.has(branch.nodeCode),
                  'is-selected': !readonly && selectedCode === branch.nodeCode
                }
              ]"
              @click="!readonly && emit('select', branch)"
            >
              <div class="card-head">
                <span class="card-title">{{ branch.nodeName }}</span>
                <span v-if="node.type === 'CONDITION_GROUP'" class="cond-prio">
                  {{ branch.isDefault ? '默认' : `优先级 ${branch.priority || idx + 1}` }}
                </span>
                <button
                  v-if="!readonly && !branch.isDefault"
                  type="button"
                  class="card-del"
                  title="删除分支"
                  @click.stop="removeBranch(idx)"
                >
                  ×
                </button>
              </div>
              <div class="card-body">
                <span v-if="node.type === 'CONDITION_GROUP'">
                  {{ formatCondPreview(branch) }}
                </span>
                <span v-else>并行分支，全部审毕后自动汇聚</span>
              </div>
            </div>

            <!-- 分支卡片下方 + 号 -->
            <div class="add-node-line">
              <el-popover v-if="!readonly" trigger="click" placement="right" :width="210">
                <template #reference>
                  <button type="button" class="add-btn" title="插入节点">+</button>
                </template>
                <div class="add-menu">
                  <button
                    type="button"
                    class="add-menu-item"
                    @click="
                      () => {
                        branch.childNode = createApproveNode('审批节点', branch.childNode || null)
                        emit('change')
                      }
                    "
                  >
                    <span class="dot dot-approve" />
                    审批人节点
                  </button>
                  <button
                    type="button"
                    class="add-menu-item"
                    @click="
                      () => {
                        branch.childNode = createCcNode('抄送节点', branch.childNode || null)
                        emit('change')
                      }
                    "
                  >
                    <span class="dot dot-cc" />
                    抄送人节点
                  </button>
                  <button
                    type="button"
                    class="add-menu-item"
                    @click="
                      () => {
                        branch.childNode = createConditionGroupNode(branch.childNode || null)
                        emit('change')
                      }
                    "
                  >
                    <span class="dot dot-cond" />
                    条件分支
                  </button>
                </div>
              </el-popover>
            </div>
          </div>

          <!-- 递归渲染分支内子节点 -->
          <FlowTreeCardNode
            v-if="branch.childNode"
            :node="branch.childNode"
            :readonly="readonly"
            :error-codes="errorCodes"
            :highlight-map="highlightMap"
            :selected-code="selectedCode"
            @select="(n) => emit('select', n)"
            @remove-self="
              () => {
                branch.childNode = branch.childNode?.childNode || null
                emit('change')
              }
            "
            @change="emit('change')"
          />
          <div class="bottom-line-cover" />
        </div>
      </div>

      <!-- 汇聚后的 + 号 -->
      <div class="add-node-line">
        <el-popover v-if="!readonly" trigger="click" placement="right" :width="210">
          <template #reference>
            <button type="button" class="add-btn" title="插入节点">+</button>
          </template>
          <div class="add-menu">
            <button type="button" class="add-menu-item" @click="insertAfterCurrent('APPROVE')">
              <span class="dot dot-approve" />
              审批人节点
            </button>
            <button type="button" class="add-menu-item" @click="insertAfterCurrent('CC')">
              <span class="dot dot-cc" />
              抄送人节点
            </button>
            <button type="button" class="add-menu-item" @click="insertAfterCurrent('CONDITION_GROUP')">
              <span class="dot dot-cond" />
              条件分支
            </button>
            <button type="button" class="add-menu-item" @click="insertAfterCurrent('PARALLEL_GROUP')">
              <span class="dot dot-par" />
              并行分支
            </button>
          </div>
        </el-popover>
      </div>
    </div>

    <FlowTreeCardNode
      v-if="node.childNode"
      :node="node.childNode"
      :readonly="readonly"
      :error-codes="errorCodes"
      :highlight-map="highlightMap"
      :selected-code="selectedCode"
      @select="(n) => emit('select', n)"
      @remove-self="removeChild"
      @change="emit('change')"
    />
  </div>

  <!-- 3. 普通单卡片节点（START / APPROVE / CC） -->
  <div v-else class="flow-node-wrap">
    <el-tooltip
      :disabled="!readonly || !track"
      placement="right"
      :content="
        track
          ? `${statusBadgeText(track.status)}${track.assignees?.length ? ' · 办理人：' + track.assignees.join('、') : ''}${track.lastComment ? ' · 意见：' + track.lastComment : ''}${track.lastTime ? ' · ' + track.lastTime : ''}`
          : ''
      "
    >
      <div
        class="flow-card"
        :class="[
          node.type === 'START' ? 'card-start' : node.type === 'CC' ? 'card-cc' : 'card-approve',
          {
            'is-error': isError,
            'is-selected': isSelected,
            'track-done': track?.status === 'DONE',
            'track-active': track?.status === 'ACTIVE',
            'track-rejected': track?.status === 'REJECTED'
          }
        ]"
        @click="!readonly && emit('select', node)"
      >
        <div class="card-head">
          <span class="card-title">{{ node.nodeName }}</span>
          <span v-if="readonly && track" class="track-pill" :class="`pill-${track.status.toLowerCase()}`">
            {{ statusBadgeText(track.status) }}
          </span>
          <button
            v-if="!readonly && node.type !== 'START'"
            type="button"
            class="card-del"
            title="删除节点"
            @click.stop="emit('remove-self')"
          >
            ×
          </button>
        </div>
        <div class="card-body">
          <template v-if="readonly && track && track.assignees?.length">
            <div>办理人：{{ track.assignees.join('、') }}</div>
            <div v-if="track.lastComment" class="card-comment">{{ track.lastComment }}</div>
          </template>
          <template v-else>{{ cardSummary }}</template>
        </div>
      </div>
    </el-tooltip>

    <div class="add-node-line">
      <el-popover v-if="!readonly" trigger="click" placement="right" :width="210">
        <template #reference>
          <button type="button" class="add-btn" title="插入节点">+</button>
        </template>
        <div class="add-menu">
          <button type="button" class="add-menu-item" @click="insertAfterCurrent('APPROVE')">
            <span class="dot dot-approve" />
            审批人节点
          </button>
          <button type="button" class="add-menu-item" @click="insertAfterCurrent('CC')">
            <span class="dot dot-cc" />
            抄送人节点
          </button>
          <button type="button" class="add-menu-item" @click="insertAfterCurrent('CONDITION_GROUP')">
            <span class="dot dot-cond" />
            条件分支
          </button>
          <button type="button" class="add-menu-item" @click="insertAfterCurrent('PARALLEL_GROUP')">
            <span class="dot dot-par" />
            并行分支
          </button>
        </div>
      </el-popover>
    </div>

    <FlowTreeCardNode
      v-if="node.childNode"
      :node="node.childNode"
      :readonly="readonly"
      :error-codes="errorCodes"
      :highlight-map="highlightMap"
      :selected-code="selectedCode"
      @select="(n) => emit('select', n)"
      @remove-self="removeChild"
      @change="emit('change')"
    />
  </div>
</template>

<style lang="scss" scoped>
.flow-node-wrap,
.flow-branch-group,
.branch-box-wrap,
.branch-card-wrap {
  display: flex;
  flex-direction: column;
  align-items: center;
}

.flow-card {
  width: 232px;
  background: var(--slim-bg-surface);
  border: 1px solid var(--slim-border);
  border-radius: var(--slim-radius);
  box-shadow: 0 2px 8px rgba(15, 23, 42, 0.05);
  cursor: pointer;
  overflow: hidden;
  transition:
    transform 0.16s ease,
    box-shadow 0.16s ease,
    border-color 0.16s ease;
}

.flow-card:hover {
  box-shadow: 0 6px 16px rgba(15, 23, 42, 0.09);
  border-color: var(--slim-primary);
}

.flow-card.is-selected {
  border-color: var(--slim-primary);
  box-shadow: 0 0 0 3px var(--slim-primary-soft);
}

.flow-card.is-error {
  border-color: #ef4444;
  box-shadow: 0 0 0 3px rgba(239, 68, 68, 0.16);
}

.flow-card.track-done {
  border-color: #16a34a;
}

.flow-card.track-active {
  border-color: var(--slim-primary);
  box-shadow: 0 0 0 4px var(--slim-primary-soft);
}

.flow-card.track-rejected {
  border-color: #ef4444;
}

.card-head {
  padding: 8px 12px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  font-size: 13.5px;
  font-weight: 600;
  color: #ffffff;
}

.card-start .card-head {
  background: #334155;
}
.card-approve .card-head {
  background: var(--slim-primary);
}
.card-cc .card-head {
  background: #0d9488;
}
.card-cond .card-head {
  background: var(--slim-bg-subtle);
  color: var(--slim-text-primary);
  border-bottom: 1px solid var(--slim-border);
}
.card-par .card-head {
  background: #6366f1;
}

.card-title {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.cond-prio {
  font-size: 12px;
  font-weight: 500;
  color: var(--slim-text-muted);
  flex-shrink: 0;
}

.card-del {
  border: none;
  background: transparent;
  color: inherit;
  font-size: 16px;
  line-height: 1;
  cursor: pointer;
  opacity: 0.8;
  padding: 0 2px;
}

.card-del:hover {
  opacity: 1;
}

.card-body {
  padding: 11px 12px;
  font-size: 13px;
  color: var(--slim-text-secondary);
  line-height: 1.5;
  min-height: 44px;
}

.card-comment {
  margin-top: 4px;
  font-size: 12px;
  color: var(--slim-text-muted);
}

.track-pill {
  font-size: 11.5px;
  padding: 1px 7px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.22);
  color: #fff;
  flex-shrink: 0;
}

.pill-done {
  background: #16a34a;
}
.pill-active {
  background: #f59e0b;
}
.pill-rejected {
  background: #ef4444;
}

/* 垂直连接线与 + 按钮 */
.add-node-line {
  position: relative;
  width: 2px;
  min-height: 44px;
  background: color-mix(in srgb, var(--slim-border) 85%, #94a3b8);
  display: flex;
  align-items: center;
  justify-content: center;
}

.add-btn {
  width: 24px;
  height: 24px;
  border-radius: 50%;
  border: 1px solid var(--slim-primary);
  background: var(--slim-bg-surface);
  color: var(--slim-primary);
  font-size: 16px;
  line-height: 1;
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 2px 6px rgba(15, 23, 42, 0.08);
  transition:
    transform 0.15s ease,
    background 0.15s ease,
    color 0.15s ease;
}

.add-btn:hover {
  background: var(--slim-primary);
  color: #fff;
  transform: scale(1.08);
}

/* 分支横排与 T 型连线 */
.branch-box {
  position: relative;
  display: flex;
  justify-content: center;
  border-top: 2px solid color-mix(in srgb, var(--slim-border) 85%, #94a3b8);
  border-bottom: 2px solid color-mix(in srgb, var(--slim-border) 85%, #94a3b8);
  padding-top: 28px;
}

.add-branch-btn {
  position: absolute;
  top: -15px;
  left: 50%;
  transform: translateX(-50%);
  z-index: 3;
  height: 28px;
  padding: 0 12px;
  border-radius: 999px;
  border: 1px solid var(--slim-border);
  background: var(--slim-bg-surface);
  color: var(--slim-primary);
  font-size: 12.5px;
  font-weight: 500;
  cursor: pointer;
  box-shadow: 0 2px 6px rgba(15, 23, 42, 0.06);
  white-space: nowrap;
}

.add-branch-btn:hover {
  border-color: var(--slim-primary);
  background: var(--slim-primary-soft);
}

.branch-col {
  position: relative;
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 0 24px;
}

.branch-col::before {
  content: '';
  position: absolute;
  top: 0;
  bottom: 0;
  left: 50%;
  width: 2px;
  transform: translateX(-50%);
  background: color-mix(in srgb, var(--slim-border) 85%, #94a3b8);
  z-index: 0;
}

.branch-col > * {
  position: relative;
  z-index: 1;
}

.branch-col.is-first .top-line-cover {
  position: absolute;
  top: -30px;
  left: -2px;
  width: calc(50% + 2px);
  height: 4px;
  background: var(--slim-bg-canvas);
  z-index: 2;
}

.branch-col.is-last .top-line-cover {
  position: absolute;
  top: -30px;
  right: -2px;
  width: calc(50% + 2px);
  height: 4px;
  background: var(--slim-bg-canvas);
  z-index: 2;
}

.branch-col.is-first .bottom-line-cover {
  position: absolute;
  bottom: -2px;
  left: -2px;
  width: calc(50% + 2px);
  height: 4px;
  background: var(--slim-bg-canvas);
  z-index: 2;
}

.branch-col.is-last .bottom-line-cover {
  position: absolute;
  bottom: -2px;
  right: -2px;
  width: calc(50% + 2px);
  height: 4px;
  background: var(--slim-bg-canvas);
  z-index: 2;
}

/* 结束胶囊 */
.flow-end-wrap {
  display: flex;
  justify-content: center;
}

.flow-end-pill {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 7px 18px;
  border-radius: 999px;
  background: var(--slim-bg-surface);
  border: 1px solid var(--slim-border);
  font-size: 13px;
  font-weight: 600;
  color: var(--slim-text-secondary);
}

.flow-end-pill.is-done {
  border-color: #16a34a;
  color: #16a34a;
}
.flow-end-pill.is-rejected {
  border-color: #ef4444;
  color: #ef4444;
}

.end-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: currentColor;
}

/* 弹出插入菜单 */
.add-menu {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.add-menu-item {
  width: 100%;
  border: none;
  background: transparent;
  padding: 8px 10px;
  border-radius: 6px;
  display: flex;
  align-items: center;
  gap: 9px;
  font-size: 13.5px;
  color: var(--slim-text-primary);
  cursor: pointer;
  text-align: left;
}

.add-menu-item:hover {
  background: var(--slim-bg-subtle);
}

.dot {
  width: 9px;
  height: 9px;
  border-radius: 50%;
}
.dot-approve {
  background: var(--slim-primary);
}
.dot-cc {
  background: #0d9488;
}
.dot-cond {
  background: #f59e0b;
}
.dot-par {
  background: #6366f1;
}
</style>
