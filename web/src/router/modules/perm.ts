import type { RouteRecordRaw } from 'vue-router'

const permRoutes: RouteRecordRaw[] = [
  {
    path: 'perm/role',
    name: 'RoleManage',
    component: () => import('@/views/perm/RoleManageView.vue'),
    meta: { title: '角色管理', group: '组织权限', perm: 'sys:role:list', order: 20 }
  },
  {
    path: 'perm/menu',
    name: 'MenuManage',
    component: () => import('@/views/perm/MenuManageView.vue'),
    meta: { title: '菜单权限', group: '组织权限', perm: 'sys:menu:list', order: 21 }
  }
]

export default permRoutes
