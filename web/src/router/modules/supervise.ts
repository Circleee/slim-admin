import type { RouteRecordRaw } from 'vue-router'

const superviseRoutes: RouteRecordRaw[] = [
  {
    path: '/sup/center',
    name: 'SuperviseAlertCenter',
    component: () => import('@/views/supervise/SuperviseAlertView.vue'),
    meta: { title: '预警台账', perm: 'sup:alert:list', order: 45 }
  },
  {
    path: '/sup/alerts/:levelCode',
    name: 'SuperviseAlertByLevel',
    component: () => import('@/views/supervise/SuperviseAlertView.vue'),
    meta: { title: '分级预警', perm: 'sup:alert:list', activePath: '/sup/center', order: 45.5 }
  },
  {
    path: '/sup/level',
    name: 'SuperviseAlertLevel',
    component: () => import('@/views/supervise/SuperviseLevelView.vue'),
    meta: { title: '报警等级', perm: 'sup:level:list', order: 45.8 }
  },
  {
    path: '/sup/rule',
    name: 'SuperviseRuleManage',
    component: () => import('@/views/supervise/SuperviseRuleView.vue'),
    meta: { title: '监督规则', perm: 'sup:rule:list', order: 46 }
  },
  {
    path: '/sup/cdc',
    name: 'SuperviseCdcSource',
    component: () => import('@/views/supervise/SuperviseCdcView.vue'),
    meta: { title: 'CDC 采集源', perm: 'sup:cdc:list', order: 47 }
  }
]

export default superviseRoutes
