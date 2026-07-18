import { createRouter, createWebHashHistory } from 'vue-router'
import { TOKEN_KEY } from '@/api/http'
import MainLayout from '@/layout/MainLayout.vue'
import { setMenuRouteMatcher, useUserStore } from '@/stores/user'
import { failRouteProgress, finishRouteProgress, startRouteProgress } from '@/utils/routeProgress'
import { handleDynamicImportError } from '@/utils/versionCheck'
import { layoutChildRoutes } from './modules'

const WHITELIST_PATHS = new Set(['/home', '/profile', '/sys/message', '/403', '/404'])
const FLOW_PLUGIN_ENABLED = import.meta.env.VITE_ENABLE_FLOW !== 'false'

const router = createRouter({
  history: createWebHashHistory(),
  routes: [
    {
      path: '/login',
      name: 'Login',
      component: () => import('@/views/login/LoginView.vue'),
      meta: { title: '系统登录', public: true }
    },
    {
      path: '/preview/list/:code',
      name: 'LsTabStandalonePreview',
      component: () => import('@/views/cmpt/LsTabPageView.vue'),
      meta: { title: '列表预览', standalone: true }
    },
    ...(FLOW_PLUGIN_ENABLED
      ? [
          {
            path: '/flow/design/:defId?',
            name: 'FlowDesignStudio',
            component: () => import('@/views/flow/FlowDesignPageView.vue'),
            meta: { title: '流程设计器', standalone: true, perm: 'flow:def:edit' }
          }
        ]
      : []),
    {
      path: '/',
      component: MainLayout,
      redirect: '/home',
      children: layoutChildRoutes
    },
    {
      path: '/:pathMatch(.*)*',
      redirect: '/404'
    }
  ]
})

function isRouteRegistered(path: string): boolean {
  const clean = path.trim()
  if (!clean) return false
  if (/^https?:\/\//i.test(clean)) return true
  const resolved = router.resolve(clean)
  if (!resolved.matched.length) return false
  const last = resolved.matched[resolved.matched.length - 1]
  if (last.name === 'NotFound' || last.path.includes('pathMatch')) return false
  return true
}

setMenuRouteMatcher(isRouteRegistered)

router.beforeEach(async (to) => {
  startRouteProgress()
  const hasToken = Boolean(localStorage.getItem(TOKEN_KEY))
  if (!to.meta.public && !hasToken) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (to.path === '/login' && hasToken) {
    return { path: '/home' }
  }
  if (!to.meta.public && hasToken && !WHITELIST_PATHS.has(to.path)) {
    const userStore = useUserStore()
    try {
      await userStore.ensureAccessLoaded()
    } catch {
      return { path: '/login' }
    }

    // 命中带 redirect 配置的目录或菜单时自动跳转目标路径（防止自循环）
    const matchedMenu = userStore.findMenuByRoute(to.fullPath, to.path)
    if (
      matchedMenu?.redirect &&
      matchedMenu.redirect !== to.fullPath &&
      matchedMenu.redirect !== to.path &&
      !matchedMenu.redirect.startsWith('http')
    ) {
      return matchedMenu.redirect
    }

    const requiredPerm = to.meta.perm as string | undefined
    const isDynamicList =
      to.path === '/table' || to.path.startsWith('/cmpt/list/') || to.path.startsWith('/preview/list/')
    const allowedByPerm = requiredPerm
      ? userStore.hasPerm(requiredPerm)
      : isDynamicList
        ? userStore.hasPerm('cmpt:lstab:list') || userStore.hasPerm('cmpt:help:view')
        : false
    const allowedByMenu = userStore.hasRouteAccess(to.fullPath, to.path)
    if (!allowedByPerm && !allowedByMenu) {
      return { path: '/403' }
    }
  }
  return true
})

router.afterEach((to) => {
  finishRouteProgress()
  const userStore = useUserStore()
  const matched = userStore.findMenuByRoute(to.fullPath, to.path)
  const queryTitle = typeof to.query.title === 'string' ? to.query.title.trim() : ''
  const title = queryTitle || matched?.menuName || (to.meta.title as string) || ''
  document.title = title ? `${title} · SlimAdmin` : 'SlimAdmin'
})

router.onError((err) => {
  failRouteProgress()
  handleDynamicImportError(err)
})

export default router
