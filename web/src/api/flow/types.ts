// ===== 卡片流程树数据结构（与后端 FlowTreeModels 100% 对齐） =====

export type FlowCardNodeType =
  | 'START'
  | 'APPROVE'
  | 'CC'
  | 'GATEWAY_EXCLUSIVE'
  | 'GATEWAY_PARALLEL'
  | 'CONDITION_GROUP'
  | 'CONDITION_BRANCH'
  | 'PARALLEL_GROUP'
  | 'PARALLEL_BRANCH'
  | 'END'

export interface ApproverRuleItem {
  op: 'OR' | 'AND' | 'NOT'
  type: 'USER' | 'ROLE' | 'ORG' | 'STARTER' | 'STARTER_ORG' | 'PREV_ORG' | 'VAR_USER' | 'SELF_SELECT'
  userIds?: string[]
  roleIds?: string[]
  orgIds?: string[]
  relation?: 'SAME' | 'UP' | 'DOWN'
  level?: number
  varKey?: string
}

export interface ConditionRule {
  field: string
  op: 'EQ' | 'NEQ' | 'GT' | 'GTE' | 'LT' | 'LTE' | 'IN' | 'NOT_IN' | 'CONTAINS' | 'IS_EMPTY' | 'IS_NOT_EMPTY'
  value?: string | number | string[]
}

export interface ConditionGroup {
  logic: 'AND' | 'OR'
  rules: ConditionRule[]
}

export interface NodeButtonConfig {
  code: 'AGREE' | 'RETURN' | 'REJECT_END' | 'TRANSFER' | 'ADD_SIGN' | 'AGREE_END'
  label: string
  visible: boolean
  defaultComment?: string
  returnTarget?: 'PREV' | 'START' | 'ANY_HISTORY'
}

export interface FlowVarSchema {
  key: string
  label: string
  type: 'text' | 'number' | 'dict' | 'boolean'
  dictType?: string
  required?: boolean
}

export interface FlowTreeNode {
  nodeCode: string
  nodeName: string
  type: FlowCardNodeType
  approveMode?: 'OR' | 'AND' | 'RATIO' | 'SEQ'
  passRatio?: number
  selectMode?: 'AUTO' | 'PRE_SELECT'
  emptyStrategy?: 'AUTO_PASS' | 'ADMIN_FALLBACK' | 'BLOCK_ERROR'
  fallbackUserIds?: string[]
  autoSkipSameApprover?: boolean
  approverRules?: ApproverRuleItem[]
  buttons?: NodeButtonConfig[]
  fieldPerms?: Record<string, string>
  ccRules?: ApproverRuleItem[]
  sendNotice?: boolean
  priority?: number
  isDefault?: boolean
  condition?: ConditionGroup
  branches?: FlowTreeNode[]
  childNode?: FlowTreeNode | null
  // 自由连线画布模式
  mode?: 'TREE' | 'GRAPH'
  graphNodes?: FlowGraphNode[]
  graphEdges?: FlowGraphEdge[]
}

export interface FlowGraphNode {
  nodeCode: string
  nodeName: string
  type: 'START' | 'APPROVE' | 'CC' | 'GATEWAY_EXCLUSIVE' | 'GATEWAY_PARALLEL' | 'END'
  x: number
  y: number
  approveMode?: 'OR' | 'AND' | 'RATIO' | 'SEQ'
  passRatio?: number
  selectMode?: 'AUTO' | 'PRE_SELECT'
  emptyStrategy?: 'AUTO_PASS' | 'ADMIN_FALLBACK' | 'BLOCK_ERROR'
  fallbackUserIds?: string[]
  autoSkipSameApprover?: boolean
  approverRules?: ApproverRuleItem[]
  buttons?: NodeButtonConfig[]
  fieldPerms?: Record<string, string>
  ccRules?: ApproverRuleItem[]
  sendNotice?: boolean
}

export interface FlowGraphEdge {
  id: string
  source: string
  target: string
  sourceHandle?: string
  targetHandle?: string
  label?: string
  priority?: number
  isDefault?: boolean
  condition?: ConditionGroup
}

export interface FlowValidationError {
  nodeCode: string
  nodeName: string
  message: string
}

// ===== 流程分类 & 定义 =====

export interface FlowCategoryRecord {
  id: string
  catCode: string
  catName: string
  icon: string
  sortNo: number
  disabled: boolean
}

export interface FlowDefSummary {
  extId: string
  defId: string
  flowCode: string
  flowName: string
  catId: string
  catName: string
  icon: string
  themeColor: string
  bizType: string
  bizRef: string
  version: string
  isPublish: number
  activityStatus: number
  remark: string
  updateTime: string
}

export interface FlowDefDetail {
  extId: string
  defId: string
  flowCode: string
  flowName: string
  catId: string
  appId: string
  icon: string
  themeColor: string
  titleTmpl: string
  bizType: string
  bizRef: string
  version: string
  isPublish: number
  activityStatus: number
  varSchema: FlowVarSchema[]
  uiTree: FlowTreeNode
  starterScope: Record<string, unknown>
  remark: string
}

export interface FlowDefSavePayload {
  defId?: string | null
  flowCode: string
  flowName: string
  catId?: string
  appId?: string
  icon?: string
  themeColor?: string
  titleTmpl?: string
  bizType?: string
  bizRef?: string
  varSchema?: FlowVarSchema[]
  uiTree?: FlowTreeNode
  starterScope?: Record<string, unknown>
  remark?: string
}

// ===== 运行态 & 个人审批中心 =====

export interface FlowUserBrief {
  id: string
  username: string
  realName: string
  orgName: string
}

export interface PreviewNextResult {
  nextNodeCode: string
  nextNodeName: string
  nextNodeKind: string
  approveMode: string
  selectMode: string
  candidates: FlowUserBrief[]
}

export interface FlowStartPayload {
  flowCode: string
  bizType?: string
  bizKey?: string
  bizRef?: string
  title?: string
  bizSummary?: Record<string, unknown>
  attachments?: string[]
  variables?: Record<string, unknown>
  selectedNextAssignees?: string[]
  comment?: string
}

export interface FlowStartResult {
  instanceId: string
  instanceNo: string
  title: string
  bizStatus: string
  currentNodeNames: string[]
}

export interface FlowActionPayload {
  taskId: string
  action: 'AGREE' | 'RETURN' | 'REJECT_END' | 'AGREE_END' | 'TRANSFER' | 'ADD_SIGN' | 'SUB_SIGN'
  comment?: string
  targetNodeCode?: string
  targetUserIds?: string[]
  selectedNextAssignees?: string[]
  variables?: Record<string, unknown>
}

export interface ActiveTaskView {
  taskId: string
  nodeCode: string
  nodeName: string
  approveMode: string
  buttons: NodeButtonConfig[]
  returnTargets: Array<{ nodeCode: string; nodeName: string }>
  fieldPerms: Record<string, string>
}

export interface InstanceDetailView {
  instanceId: string
  instanceNo: string
  defId: string
  flowCode: string
  flowName: string
  title: string
  bizType: string
  bizKey: string
  bizRef: string
  bizSummary: Record<string, unknown>
  attachments: string[]
  starterId: string
  starterName: string
  starterOrgName: string
  bizStatus: 'RUNNING' | 'APPROVED' | 'REJECTED' | 'CANCELED' | 'TERMINATED' | string
  startTime: string
  endTime: string
  currentNodeNames: string[]
  currentAssignees: FlowUserBrief[]
  myActiveTask: ActiveTaskView | null
  canWithdraw: boolean
  canCancel: boolean
}

export interface TrackItem {
  id: string
  nodeCode: string
  nodeName: string
  targetNodeCode?: string
  operatorId: string
  operatorName: string
  operatorOrgName: string
  action: string
  actionLabel: string
  comment: string
  time: string
}

export interface NodeHighlight {
  status: 'DONE' | 'ACTIVE' | 'REJECTED' | 'PENDING'
  assignees: string[]
  lastOperator: string
  lastComment: string
  lastTime: string
}

export interface FlowTrackView {
  instanceId: string
  bizStatus: string
  uiTree: FlowTreeNode | null
  highlightMap: Record<string, NodeHighlight>
  timeline: TrackItem[]
}

export interface FlowCenterItem {
  instanceId: string
  taskId: string | null
  ccId: string | null
  instanceNo: string
  flowCode: string
  flowName: string
  title: string
  bizType: string
  bizKey: string
  bizRef: string
  bizSummary: Record<string, unknown>
  starterName: string
  starterOrgName: string
  nodeCode: string
  nodeName: string
  bizStatus: string
  isRead: boolean | null
  time: string
}

export interface StartableFlowItem {
  defId: string
  flowCode: string
  flowName: string
  catId: string
  catName: string
  icon: string
  themeColor: string
  bizType: string
  bizRef: string
  varSchema: FlowVarSchema[]
  remark: string
}
