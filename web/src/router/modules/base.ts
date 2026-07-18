import type { RouteRecordRaw } from 'vue-router'

const baseRoutes: RouteRecordRaw[] = [
  {
    path: 'home',
    name: 'Home',
    component: () => import('@/views/home/HomeDashboard.vue'),
    meta: { title: '系统首页', group: '首页', order: 1 }
  },
  {
    path: 'iframe/:slug(.*)',
    name: 'IframePage',
    component: () => import('@/views/common/IframeStubView.vue'),
    meta: { title: '内嵌页面', group: '扩展页面', order: 94 }
  },
  {
    path: 'profile',
    name: 'UserProfile',
    component: () => import('@/views/profile/ProfileView.vue'),
    meta: { title: '个人资料', group: '个人中心', order: 95 }
  },
  {
    path: '403',
    name: 'Forbidden',
    component: () => import('@/views/error/ForbiddenView.vue'),
    meta: { title: '无访问权限', group: '系统', order: 98 }
  },
  {
    path: '404',
    name: 'NotFound',
    component: () => import('@/views/error/NotFoundView.vue'),
    meta: { title: '页面不存在', group: '系统', order: 99 }
  }
]

export default baseRoutes
