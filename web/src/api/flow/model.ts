import type { FlowGraphEdge, FlowGraphNode, FlowTreeNode, NodeButtonConfig } from './types'

let seqCounter = 1

export function genNodeCode(prefix: string): string {
  seqCounter += 1
  return `${prefix}_${Date.now().toString(36)}_${seqCounter}`
}

export function createDefaultButtons(): NodeButtonConfig[] {
  return [
    {
      code: 'AGREE',
      label: '同意',
      visible: true,
      defaultComment: '同意，请按规定办理',
      returnTarget: 'PREV'
    },
    {
      code: 'RETURN',
      label: '退回',
      visible: true,
      defaultComment: '请修改后重新提交',
      returnTarget: 'PREV'
    },
    {
      code: 'REJECT_END',
      label: '拒绝并终止',
      visible: true,
      defaultComment: '不同意',
      returnTarget: 'PREV'
    },
    { code: 'TRANSFER', label: '转办', visible: true, defaultComment: '', returnTarget: 'PREV' },
    { code: 'ADD_SIGN', label: '加签', visible: false, defaultComment: '', returnTarget: 'PREV' },
    {
      code: 'AGREE_END',
      label: '直接办结',
      visible: false,
      defaultComment: '同意并办结',
      returnTarget: 'PREV'
    }
  ]
}

export function createApproveNode(name = '审批节点', childNode: FlowTreeNode | null = null): FlowTreeNode {
  return {
    nodeCode: genNodeCode('n_apr'),
    nodeName: name,
    type: 'APPROVE',
    approveMode: 'OR',
    passRatio: 100,
    selectMode: 'AUTO',
    emptyStrategy: 'ADMIN_FALLBACK',
    fallbackUserIds: [],
    autoSkipSameApprover: false,
    approverRules: [{ op: 'OR', type: 'ROLE', roleIds: ['1'] }],
    buttons: createDefaultButtons(),
    fieldPerms: {},
    childNode
  }
}

export function createCcNode(name = '抄送人', childNode: FlowTreeNode | null = null): FlowTreeNode {
  return {
    nodeCode: genNodeCode('n_cc'),
    nodeName: name,
    type: 'CC',
    ccRules: [{ op: 'OR', type: 'USER', userIds: ['10001'] }],
    sendNotice: true,
    childNode
  }
}

export function createConditionGroupNode(childNode: FlowTreeNode | null = null): FlowTreeNode {
  return {
    nodeCode: genNodeCode('gw_cond'),
    nodeName: '条件分支',
    type: 'CONDITION_GROUP',
    branches: [
      {
        nodeCode: genNodeCode('br'),
        nodeName: '条件 1',
        type: 'CONDITION_BRANCH',
        priority: 1,
        isDefault: false,
        condition: { logic: 'AND', rules: [{ field: 'days', op: 'GT', value: 3 }] },
        childNode: createApproveNode('复审审批', null)
      },
      {
        nodeCode: genNodeCode('br_def'),
        nodeName: '其他情况（默认）',
        type: 'CONDITION_BRANCH',
        priority: 2,
        isDefault: true,
        childNode: null
      }
    ],
    childNode
  }
}

export function createParallelGroupNode(childNode: FlowTreeNode | null = null): FlowTreeNode {
  return {
    nodeCode: genNodeCode('gw_par'),
    nodeName: '并行分支',
    type: 'PARALLEL_GROUP',
    branches: [
      {
        nodeCode: genNodeCode('pbr'),
        nodeName: '并行分支 1',
        type: 'PARALLEL_BRANCH',
        childNode: createApproveNode('业务评审', null)
      },
      {
        nodeCode: genNodeCode('pbr'),
        nodeName: '并行分支 2',
        type: 'PARALLEL_BRANCH',
        childNode: createApproveNode('财务评审', null)
      }
    ],
    childNode
  }
}

export function createDefaultFlowTree(): FlowTreeNode {
  const aprCode = genNodeCode('n_apr')
  return {
    nodeCode: 'start',
    nodeName: '发起申请',
    type: 'START',
    mode: 'GRAPH',
    graphNodes: [
      { nodeCode: 'start', nodeName: '发起申请', type: 'START', x: 340, y: 40 },
      {
        nodeCode: aprCode,
        nodeName: '负责人审批',
        type: 'APPROVE',
        x: 340,
        y: 170,
        approveMode: 'OR',
        passRatio: 100,
        selectMode: 'AUTO',
        emptyStrategy: 'ADMIN_FALLBACK',
        fallbackUserIds: [],
        autoSkipSameApprover: false,
        approverRules: [{ op: 'OR', type: 'ROLE', roleIds: ['1'] }],
        buttons: createDefaultButtons(),
        fieldPerms: {}
      },
      { nodeCode: 'end', nodeName: '流程结束', type: 'END', x: 340, y: 320 }
    ],
    graphEdges: [
      {
        id: genNodeCode('e'),
        source: 'start',
        target: aprCode,
        sourceHandle: 'bottom',
        targetHandle: 'top',
        label: '发起'
      },
      {
        id: genNodeCode('e'),
        source: aprCode,
        target: 'end',
        sourceHandle: 'bottom',
        targetHandle: 'top',
        label: '同意'
      }
    ]
  }
}

/**
 * 将旧版卡片树结构自动转换为自由画布 GRAPH 数据（兼容已存在的流程定义）
 */
export function ensureGraphModel(raw: FlowTreeNode | null | undefined): FlowTreeNode {
  if (!raw) return createDefaultFlowTree()
  if (raw.mode === 'GRAPH' && Array.isArray(raw.graphNodes) && raw.graphNodes.length > 0) {
    return raw
  }

  const graphNodes: FlowGraphNode[] = []
  const graphEdges: FlowGraphEdge[] = []
  const seen = new Set<string>()

  const addNode = (n: FlowGraphNode) => {
    if (!seen.has(n.nodeCode)) {
      seen.add(n.nodeCode)
      graphNodes.push(n)
    }
  }

  let endCode = 'end'
  const findEnd = (n: FlowTreeNode | null | undefined) => {
    let cur = n
    while (cur) {
      if (cur.type === 'END') {
        endCode = cur.nodeCode || 'end'
        return
      }
      cur = cur.childNode
    }
  }
  findEnd(raw)

  const layoutChain = (
    node: FlowTreeNode | null | undefined,
    cx: number,
    startY: number,
    nextCode: string
  ): { entry: string; bottomY: number } => {
    if (!node || node.type === 'END') {
      return { entry: nextCode, bottomY: startY }
    }
    const yStep = 175
    if (node.type === 'START' || node.type === 'APPROVE' || node.type === 'CC') {
      const child = layoutChain(node.childNode, cx, startY + yStep, nextCode)
      addNode({
        nodeCode: node.nodeCode,
        nodeName: node.nodeName,
        type: node.type,
        x: cx,
        y: startY,
        approveMode: node.approveMode || 'OR',
        passRatio: node.passRatio ?? 100,
        selectMode: node.selectMode || 'AUTO',
        emptyStrategy: node.emptyStrategy || 'ADMIN_FALLBACK',
        fallbackUserIds: node.fallbackUserIds || [],
        autoSkipSameApprover: Boolean(node.autoSkipSameApprover),
        approverRules: node.approverRules || [],
        buttons: node.buttons?.length ? node.buttons : createDefaultButtons(),
        fieldPerms: node.fieldPerms || {},
        ccRules: node.ccRules || [],
        sendNotice: node.sendNotice !== false
      })
      graphEdges.push({
        id: genNodeCode('e'),
        source: node.nodeCode,
        target: child.entry,
        sourceHandle: 'bottom',
        targetHandle: 'top',
        label: node.type === 'START' ? '发起' : node.type === 'CC' ? '抄送' : '同意'
      })
      return { entry: node.nodeCode, bottomY: Math.max(startY + yStep, child.bottomY) }
    }

    if (node.type === 'CONDITION_GROUP' || node.type === 'PARALLEL_GROUP') {
      const branches = node.branches || []
      const spread = 300
      const isParallel = node.type === 'PARALLEL_GROUP'
      const gwCode = isParallel ? `${node.nodeCode}_fork` : node.nodeCode
      const joinCode = isParallel ? `${node.nodeCode}_join` : ''

      // 计算仅非空分支的水平排布，让空分支（直达汇聚节点）走右侧弧线不与主链挤在一起
      let maxBranchBottom = startY + yStep
      const branchEntries: Array<{ br: FlowTreeNode; entry: string; isDirectSkip: boolean }> = []
      const placeholderTarget = isParallel ? joinCode : '__AFTER__'

      const nonEmptyBranches = branches.filter((b) => Boolean(b.childNode))
      let nonEmptyIdx = 0
      branches.forEach((br) => {
        if (!br.childNode) {
          branchEntries.push({ br, entry: placeholderTarget, isDirectSkip: true })
          return
        }
        const count = nonEmptyBranches.length
        const bx = count === 1 ? cx - 150 : cx + (nonEmptyIdx - (count - 1) / 2) * spread
        nonEmptyIdx += 1
        const res = layoutChain(br.childNode, bx, startY + yStep, placeholderTarget)
        branchEntries.push({ br, entry: res.entry, isDirectSkip: false })
        maxBranchBottom = Math.max(maxBranchBottom, res.bottomY)
      })

      const afterStartY = isParallel ? maxBranchBottom + yStep : maxBranchBottom
      const after = layoutChain(node.childNode, cx, afterStartY, nextCode)

      if (!isParallel) {
        for (const e of graphEdges) {
          if (e.target === '__AFTER__') e.target = after.entry
        }
      }

      addNode({
        nodeCode: gwCode,
        nodeName: node.nodeName || (isParallel ? '并行分叉' : '条件分支'),
        type: isParallel ? 'GATEWAY_PARALLEL' : 'GATEWAY_EXCLUSIVE',
        x: cx,
        y: startY
      })

      branchEntries.forEach(({ br, entry, isDirectSkip }, idx) => {
        const targetCode = entry === '__AFTER__' ? after.entry : entry
        graphEdges.push({
          id: genNodeCode('e'),
          source: gwCode,
          target: targetCode,
          sourceHandle: isDirectSkip ? 'right' : 'bottom',
          targetHandle: isDirectSkip ? 'right' : 'top',
          label: br.nodeName || (br.isDefault ? '默认分支' : `条件 ${idx + 1}`),
          priority: br.priority ?? idx + 1,
          isDefault: Boolean(br.isDefault),
          condition: br.condition
        })
      })

      if (isParallel) {
        addNode({
          nodeCode: joinCode,
          nodeName: '并行汇聚',
          type: 'GATEWAY_PARALLEL',
          x: cx,
          y: maxBranchBottom
        })
        graphEdges.push({
          id: genNodeCode('e'),
          source: joinCode,
          target: after.entry,
          sourceHandle: 'bottom',
          targetHandle: 'top',
          label: '汇聚'
        })
      }

      return { entry: gwCode, bottomY: Math.max(afterStartY, after.bottomY) }
    }

    return layoutChain(node.childNode, cx, startY, nextCode)
  }

  const res = layoutChain(raw, 360, 40, endCode)
  addNode({
    nodeCode: endCode,
    nodeName: '流程结束',
    type: 'END',
    x: 360,
    y: res.bottomY
  })

  return {
    nodeCode: 'start',
    nodeName: raw.nodeName || '发起申请',
    type: 'START',
    mode: 'GRAPH',
    graphNodes,
    graphEdges
  }
}
