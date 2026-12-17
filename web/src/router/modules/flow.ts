import type { RouteRecordRaw } from 'vue-router'

const flowRoutes: RouteRecordRaw[] = [
  {
    path: 'flow/manage/def',
    name: 'FlowDefManage',
    component: () => import('@/views/flow/FlowDefManageView.vue'),
    meta: { title: '流程模型', group: '流程管理', perm: 'flow:def:list', order: 51 }
  },
  {
    path: 'flow/manage/instance',
    name: 'FlowMonitor',
    component: () => import('@/views/flow/FlowMonitorView.vue'),
    meta: { title: '流程监控', group: '流程管理', perm: 'flow:admin:list', order: 52 }
  }
]

// 审批流程模块默认开启，如需按插件裁剪可在 .env 中设置 VITE_ENABLE_FLOW=false
export default import.meta.env.VITE_ENABLE_FLOW !== 'false' ? flowRoutes : []
