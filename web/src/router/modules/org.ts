import type { RouteRecordRaw } from 'vue-router'

const orgRoutes: RouteRecordRaw[] = [
  {
    path: 'perm/org',
    name: 'OrgManage',
    component: () => import('@/views/org/OrgManageView.vue'),
    meta: { title: '机构管理', group: '组织权限', perm: 'sys:org:list', order: 11 }
  },
  {
    path: 'perm/user',
    name: 'UserManage',
    component: () => import('@/views/user/UserManageView.vue'),
    meta: { title: '用户管理', group: '组织权限', perm: 'sys:user:list', order: 12 }
  },
  {
    path: 'perm/post',
    name: 'PostManage',
    component: () => import('@/views/org/PostManageView.vue'),
    meta: { title: '岗位管理', group: '组织权限', perm: 'sys:post:list', order: 15 }
  }
]

export default orgRoutes
