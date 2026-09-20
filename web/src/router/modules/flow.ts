import type { RouteRecordRaw } from 'vue-router'

const flowRoutes: RouteRecordRaw[] = [
  {
    path: 'flow/start',
    name: 'FlowStart',
    component: () => import('@/views/flow/FlowStartView.vue'),
    meta: { title: '发起申请', group: '审批中心', perm: 'flow:center:start', order: 50 }
  },
  {
    path: 'flow/todo',
    name: 'FlowTodo',
    component: () => import('@/views/flow/FlowCenterListView.vue'),
    meta: { title: '我的待办', group: '审批中心', perm: 'flow:center:todo', centerMode: 'todo', order: 51 }
  },
  {
    path: 'flow/done',
    name: 'FlowDone',
    component: () => import('@/views/flow/FlowCenterListView.vue'),
    meta: { title: '我的已办', group: '审批中心', perm: 'flow:center:done', centerMode: 'done', order: 52 }
  },
  {
    path: 'flow/started',
    name: 'FlowStarted',
    component: () => import('@/views/flow/FlowCenterListView.vue'),
    meta: {
      title: '我发起的',
      group: '审批中心',
      perm: 'flow:center:started',
      centerMode: 'started',
      order: 53
    }
  },
  {
    path: 'flow/cc',
    name: 'FlowCc',
    component: () => import('@/views/flow/FlowCenterListView.vue'),
    meta: { title: '抄送我的', group: '审批中心', perm: 'flow:center:cc', centerMode: 'cc', order: 54 }
  },
  {
    path: 'flow/manage/def',
    name: 'FlowDefManage',
    component: () => import('@/views/flow/FlowDefManageView.vue'),
    meta: { title: '流程模型', group: '审批中心', perm: 'flow:def:list', order: 55 }
  },
  {
    path: 'flow/manage/instance',
    name: 'FlowMonitor',
    component: () => import('@/views/flow/FlowMonitorView.vue'),
    meta: { title: '流程监控', group: '审批中心', perm: 'flow:admin:list', order: 56 }
  }
]

// 审批流程模块默认开启，如需按插件裁剪可在 .env 中设置 VITE_ENABLE_FLOW=false
export default import.meta.env.VITE_ENABLE_FLOW !== 'false' ? flowRoutes : []
