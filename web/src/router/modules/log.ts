import type { RouteRecordRaw } from 'vue-router'

const logRoutes: RouteRecordRaw[] = [
  {
    path: 'log/oper',
    name: 'OperLog',
    component: () => import('@/views/log/OperLogView.vue'),
    meta: { title: '操作日志', group: '日志审计', perm: 'sys:operlog:list', order: 81 }
  },
  {
    path: 'log/login',
    name: 'LoginLog',
    component: () => import('@/views/log/LoginLogView.vue'),
    meta: { title: '登录日志', group: '日志审计', perm: 'sys:loginlog:list', order: 82 }
  },
  {
    path: 'log/online',
    name: 'OnlineUserManage',
    component: () => import('@/views/log/OnlineUserView.vue'),
    meta: { title: '在线用户', group: '日志审计', perm: 'sys:online:list', order: 83 }
  },
  {
    path: 'log/monitor',
    name: 'ServerMonitor',
    component: () => import('@/views/log/ServerMonitorView.vue'),
    meta: { title: '服务监控', group: '日志审计', perm: 'sys:monitor:view', order: 84 }
  }
]

export default logRoutes
