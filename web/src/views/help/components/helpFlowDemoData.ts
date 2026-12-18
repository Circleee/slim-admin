import { createDefaultButtons, type FlowTrackView, type InstanceDetailView } from '@/api/flow'

/**
 * 审批流组件帮助页演示专用假数据（仅前端本地展示，不请求也不修改后端数据）
 */
export const DEMO_FLOW_INSTANCE_ID = 'demo-flow-instance-preview'

export const DEMO_FLOW_DETAIL: InstanceDetailView = {
  instanceId: DEMO_FLOW_INSTANCE_ID,
  instanceNo: 'FL202612180001',
  defId: 'demo-def-leave',
  flowCode: 'demo_leave_apply',
  flowName: '员工请假审批（演示专用）',
  title: '张明的年假申请（演示数据）',
  bizType: 'SUMMARY',
  bizKey: 'demo-biz-001',
  bizRef: '',
  bizSummary: {
    请假类型: '年假',
    请假天数: '4 天',
    起止日期: '2026-12-21 至 2026-12-24',
    申请事由: '年度探亲休假，研发工作已提前完成交接'
  },
  attachments: [],
  starterId: 'demo-u-1',
  starterName: '张明',
  starterOrgName: '研发中心',
  bizStatus: 'RUNNING',
  startTime: '2026-12-18 09:30:00',
  endTime: '',
  currentNodeNames: ['分管领导复核'],
  currentAssignees: [
    {
      id: 'demo-u-3',
      username: 'wangfang',
      realName: '王芳',
      orgName: '集团总部'
    }
  ],
  myActiveTask: {
    taskId: 'demo-task-002',
    nodeCode: 'n_leader',
    nodeName: '分管领导复核',
    approveMode: 'OR',
    buttons: createDefaultButtons(),
    returnTargets: [{ nodeCode: 'n_dept', nodeName: '部门主管审批' }],
    fieldPerms: {}
  },
  canWithdraw: true,
  canCancel: true
}

export const DEMO_FLOW_TRACK: FlowTrackView = {
  instanceId: DEMO_FLOW_INSTANCE_ID,
  bizStatus: 'RUNNING',
  uiTree: {
    nodeCode: 'start',
    nodeName: '发起申请',
    type: 'START',
    mode: 'GRAPH',
    graphNodes: [
      { nodeCode: 'start', nodeName: '发起申请', type: 'START', x: 60, y: 120 },
      { nodeCode: 'n_dept', nodeName: '部门主管审批', type: 'APPROVE', x: 250, y: 112 },
      { nodeCode: 'n_leader', nodeName: '分管领导复核', type: 'APPROVE', x: 470, y: 112 },
      { nodeCode: 'n_hr', nodeName: '人事备案', type: 'APPROVE', x: 690, y: 112 },
      { nodeCode: 'end', nodeName: '流程结束', type: 'END', x: 890, y: 120 }
    ],
    graphEdges: [
      {
        id: 'e_demo_1',
        source: 'start',
        target: 'n_dept',
        sourceHandle: 'right',
        targetHandle: 'left',
        label: '提交'
      },
      {
        id: 'e_demo_2',
        source: 'n_dept',
        target: 'n_leader',
        sourceHandle: 'right',
        targetHandle: 'left',
        label: '天数 > 3 天'
      },
      {
        id: 'e_demo_3',
        source: 'n_leader',
        target: 'n_hr',
        sourceHandle: 'right',
        targetHandle: 'left',
        label: '同意'
      },
      {
        id: 'e_demo_4',
        source: 'n_hr',
        target: 'end',
        sourceHandle: 'right',
        targetHandle: 'left',
        label: '归档'
      }
    ]
  },
  highlightMap: {
    start: {
      status: 'DONE',
      assignees: ['张明'],
      lastOperator: '张明',
      lastComment: '发起年假申请，共 4 天',
      lastTime: '2026-12-18 09:30:00'
    },
    n_dept: {
      status: 'DONE',
      assignees: ['李华'],
      lastOperator: '李华',
      lastComment: '工作已交接妥当，同意请假',
      lastTime: '2026-12-18 10:12:18'
    },
    n_leader: {
      status: 'ACTIVE',
      assignees: ['王芳'],
      lastOperator: '',
      lastComment: '',
      lastTime: ''
    },
    n_hr: {
      status: 'PENDING',
      assignees: ['周敏'],
      lastOperator: '',
      lastComment: '',
      lastTime: ''
    },
    end: {
      status: 'PENDING',
      assignees: [],
      lastOperator: '',
      lastComment: '',
      lastTime: ''
    }
  },
  timeline: [
    {
      id: 'tl-1',
      nodeCode: 'start',
      nodeName: '发起申请',
      operatorId: 'demo-u-1',
      operatorName: '张明',
      operatorOrgName: '研发中心',
      action: 'START',
      actionLabel: '发起审批',
      comment: '年度探亲休假 4 天，项目任务已提前交接给同组同事。',
      time: '2026-12-18 09:30:00'
    },
    {
      id: 'tl-2',
      nodeCode: 'n_dept',
      nodeName: '部门主管审批',
      operatorId: 'demo-u-2',
      operatorName: '李华',
      operatorOrgName: '研发中心',
      action: 'AGREE',
      actionLabel: '审批通过',
      comment: '情况属实，同意，请按规定办理。',
      time: '2026-12-18 10:12:18'
    },
    {
      id: 'tl-3',
      nodeCode: 'n_leader',
      nodeName: '分管领导复核',
      operatorId: 'demo-u-3',
      operatorName: '王芳',
      operatorOrgName: '集团总部',
      action: 'PENDING',
      actionLabel: '待审批',
      comment: '当前停留在分管领导复核环节（演示数据）。',
      time: '2026-12-18 10:12:20'
    }
  ]
}
