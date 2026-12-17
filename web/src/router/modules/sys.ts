import type { RouteRecordRaw } from 'vue-router'

const sysRoutes: RouteRecordRaw[] = [
  {
    path: 'sys/config',
    name: 'ConfigManage',
    component: () => import('@/views/sys/ConfigManageView.vue'),
    meta: { title: '参数配置', group: '系统配置', perm: 'sys:config:list', order: 21 }
  },
  {
    path: 'sys/notice',
    name: 'NoticeManage',
    component: () => import('@/views/sys/NoticeManageView.vue'),
    meta: { title: '通知公告', group: '系统配置', perm: 'sys:notice:list', order: 22 }
  },
  {
    path: 'sys/file',
    name: 'FileManage',
    component: () => import('@/views/sys/FileManageView.vue'),
    meta: { title: '文件管理', group: '系统配置', perm: 'sys:file:list', order: 23 }
  },
  {
    path: 'sys/job',
    name: 'JobManage',
    component: () => import('@/views/sys/JobManageView.vue'),
    meta: { title: '定时任务', group: '系统配置', perm: 'sys:job:list', order: 24 }
  },
  {
    path: 'sys/message',
    name: 'UserMessage',
    component: () => import('@/views/sys/UserMessageView.vue'),
    meta: { title: '我的消息', group: '系统配置', order: 25 }
  },
  {
    path: 'sys/notify/channel',
    name: 'NotifyChannelManage',
    component: () => import('@/views/sys/NotifyChannelView.vue'),
    meta: { title: '通知通道', group: '系统配置', perm: 'sys:notify:channel:list', order: 26 }
  },
  {
    path: 'sys/notify/log',
    name: 'NotifyLogManage',
    component: () => import('@/views/sys/NotifyLogView.vue'),
    meta: { title: '发送日志', group: '系统配置', perm: 'sys:notify:log:list', order: 27 }
  }
]

export default sysRoutes
