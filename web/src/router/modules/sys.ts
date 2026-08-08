import type { RouteRecordRaw } from 'vue-router'

const sysRoutes: RouteRecordRaw[] = [
  {
    path: 'sys/dict',
    name: 'DictManage',
    component: () => import('@/views/sys/DictManageView.vue'),
    meta: { title: '字典管理', group: '常用组件', perm: 'sys:dict:list', order: 30 }
  },
  {
    path: 'sys/config',
    name: 'ConfigManage',
    component: () => import('@/views/sys/ConfigManageView.vue'),
    meta: { title: '参数配置', group: '系统配置', perm: 'sys:config:list', order: 31 }
  },
  {
    path: 'sys/notice',
    name: 'NoticeManage',
    component: () => import('@/views/sys/NoticeManageView.vue'),
    meta: { title: '通知公告', group: '系统配置', perm: 'sys:notice:list', order: 32 }
  },
  {
    path: 'sys/file',
    name: 'FileManage',
    component: () => import('@/views/sys/FileManageView.vue'),
    meta: { title: '文件管理', group: '系统配置', perm: 'sys:file:list', order: 33 }
  },
  {
    path: 'sys/job',
    name: 'JobManage',
    component: () => import('@/views/sys/JobManageView.vue'),
    meta: { title: '定时任务', group: '系统配置', perm: 'sys:job:list', order: 34 }
  },
  {
    path: 'sys/message',
    name: 'UserMessage',
    component: () => import('@/views/sys/UserMessageView.vue'),
    meta: { title: '我的消息', group: '系统配置', order: 35 }
  },
  {
    path: 'sys/notify/channel',
    name: 'NotifyChannelManage',
    component: () => import('@/views/sys/NotifyChannelView.vue'),
    meta: { title: '通知通道', group: '系统配置', perm: 'sys:notify:channel:list', order: 36 }
  },
  {
    path: 'sys/notify/log',
    name: 'NotifyLogManage',
    component: () => import('@/views/sys/NotifyLogView.vue'),
    meta: { title: '发送日志', group: '系统配置', perm: 'sys:notify:log:list', order: 37 }
  }
]

export default sysRoutes
