import type { RouteRecordRaw } from 'vue-router'

const FLOW_PLUGIN_ENABLED = import.meta.env.VITE_ENABLE_FLOW !== 'false'

const cmptRoutes: RouteRecordRaw[] = [
  {
    path: 'res/datasource',
    name: 'DatasourceManage',
    component: () => import('@/views/res/DatasourceManageView.vue'),
    meta: { title: '数据源管理', group: '资源管理', perm: 'cmpt:ds:list', order: 31 }
  },
  {
    path: 'res/table',
    name: 'TableResourceManage',
    component: () => import('@/views/res/TableResourceView.vue'),
    meta: { title: '数据表管理', group: '资源管理', perm: 'cmpt:res:list', order: 32 }
  },
  {
    path: 'res/script',
    name: 'SqlScriptManage',
    component: () => import('@/views/res/SqlScriptView.vue'),
    meta: { title: 'SQL脚本管理', group: '资源管理', perm: 'cmpt:res:list', order: 33 }
  },
  {
    path: 'cmpt/dict',
    name: 'DictManage',
    component: () => import('@/views/sys/DictManageView.vue'),
    meta: { title: '字典管理', group: '常用组件', perm: 'sys:dict:list', order: 41 }
  },
  {
    path: 'cmpt/lstab',
    name: 'LsTabManage',
    component: () => import('@/views/cmpt/LsTabManageView.vue'),
    meta: { title: '列表模型', group: '常用组件', perm: 'cmpt:lstab:list', order: 42 }
  },
  {
    path: 'table',
    name: 'DynamicTablePage',
    component: () => import('@/views/cmpt/LsTabPageView.vue'),
    meta: { title: '动态列表', group: '常用组件', order: 42.5 }
  },
  {
    path: 'cmpt/list/:code',
    name: 'LsTabRuntimePage',
    component: () => import('@/views/cmpt/LsTabPageView.vue'),
    meta: { title: '动态列表', group: '常用组件', order: 43 }
  },
  {
    path: 'cmpt/dialog',
    name: 'DialogManage',
    component: () => import('@/views/cmpt/DialogManageView.vue'),
    meta: { title: '选择弹窗', group: '常用组件', perm: 'cmpt:dialog:list', order: 44 }
  },
  {
    path: 'help/dict',
    name: 'HelpDictComponent',
    component: () => import('@/views/help/ComponentHelpView.vue'),
    meta: { title: '字典组件', group: '组件帮助', perm: 'cmpt:help:view', helpSection: 'dict', order: 71 }
  },
  {
    path: 'help/lstab',
    name: 'HelpLsTabComponent',
    component: () => import('@/views/help/ComponentHelpView.vue'),
    meta: { title: '列表组件', group: '组件帮助', perm: 'cmpt:help:view', helpSection: 'lstab', order: 72 }
  },
  {
    path: 'help/dialog',
    name: 'HelpDialogComponent',
    component: () => import('@/views/help/ComponentHelpView.vue'),
    meta: {
      title: '选择弹窗组件',
      group: '组件帮助',
      perm: 'cmpt:help:view',
      helpSection: 'dialog',
      order: 73
    }
  },
  {
    path: 'help/upload',
    name: 'HelpUploadComponent',
    component: () => import('@/views/help/ComponentHelpView.vue'),
    meta: { title: '上传组件', group: '组件帮助', perm: 'cmpt:help:view', helpSection: 'upload', order: 74 }
  },
  {
    path: 'help/menu',
    name: 'HelpMenuComponent',
    component: () => import('@/views/help/ComponentHelpView.vue'),
    meta: { title: '菜单组件', group: '组件帮助', perm: 'cmpt:help:view', helpSection: 'menu', order: 75 }
  },
  {
    path: 'help/directive',
    name: 'HelpDirectiveComponent',
    component: () => import('@/views/help/ComponentHelpView.vue'),
    meta: {
      title: '指令帮助',
      group: '组件帮助',
      perm: 'cmpt:help:view',
      helpSection: 'directive',
      order: 76
    }
  },
  ...(FLOW_PLUGIN_ENABLED
    ? [
        {
          path: 'help/flow',
          name: 'HelpFlowComponent',
          component: () => import('@/views/help/ComponentHelpView.vue'),
          meta: {
            title: '审批组件',
            group: '组件帮助',
            perm: 'cmpt:help:view',
            helpSection: 'flow',
            order: 77
          }
        }
      ]
    : []),
  {
    path: 'help/uikit',
    name: 'HelpUiKitComponent',
    component: () => import('@/views/help/ComponentHelpView.vue'),
    meta: {
      title: '工具栏与弹窗',
      group: '组件帮助',
      perm: 'cmpt:help:view',
      helpSection: 'uikit',
      order: 78
    }
  },
  {
    path: 'help/perm',
    name: 'HelpPermComponent',
    component: () => import('@/views/help/ComponentHelpView.vue'),
    meta: { title: '权限帮助', group: '组件帮助', perm: 'cmpt:help:view', helpSection: 'perm', order: 79 }
  }
]

export default cmptRoutes
