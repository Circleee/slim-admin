import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { TOKEN_KEY, registerUnauthorizedCleanup } from '@/api/http'
import { closeSuperviseStream } from '@/api/supervise'
import { clearSlimMenuCache } from '@/utils/menuCache'
import {
  externalLoginApi,
  fetchUserInfoApi,
  fetchUserMenuTree,
  loginApi,
  logoutApi,
  type LoginResult,
  type MenuNode,
  type UserInfo
} from '@/api/system'
import { useDictStore } from './dict'
import { useTabsStore } from './tabs'

const USER_CACHE_KEY = 'slim-admin-user'

let routePathMatcher: ((path: string) => boolean) | null = null

/** 由路由入口注册路径存在性校验器，确保侧边栏不会渲染前端未注册/已关闭插件的死链菜单 */
export function setMenuRouteMatcher(matcher: (path: string) => boolean) {
  routePathMatcher = matcher
}

function filterRegisteredMenus(nodes: MenuNode[]): MenuNode[] {
  if (!routePathMatcher) return nodes
  const result: MenuNode[] = []
  for (const node of nodes) {
    if (node.menuType === 'C') {
      if (node.openMode === 'BLANK' && node.path) {
        result.push({ ...node, children: [] })
        continue
      }
      if (node.openMode === 'IFRAME' && node.frameSrc) {
        const iframePath = node.path || `/iframe/${node.id}`
        result.push({ ...node, path: iframePath, children: [] })
        continue
      }
      if (node.path && routePathMatcher(node.path)) {
        result.push({ ...node, children: [] })
      }
      continue
    }
    const filteredChildren = filterRegisteredMenus(node.children || [])
    if (filteredChildren.length > 0 || Boolean(node.redirect)) {
      result.push({ ...node, children: filteredChildren })
    }
  }
  return result
}

function filterVisibleNavMenus(nodes: MenuNode[]): MenuNode[] {
  const result: MenuNode[] = []
  for (const node of nodes) {
    if (node.visible === false) continue
    if (node.menuType === 'C') {
      result.push({ ...node, children: [] })
      continue
    }
    const visibleChildren = filterVisibleNavMenus(node.children || [])
    if (visibleChildren.length > 0) {
      result.push({ ...node, children: visibleChildren })
    }
  }
  return result
}

function loadCachedUser(): UserInfo | null {
  try {
    const raw = localStorage.getItem(USER_CACHE_KEY)
    return raw ? JSON.parse(raw) : null
  } catch {
    return null
  }
}

export const useUserStore = defineStore('user', () => {
  const token = ref<string>(localStorage.getItem(TOKEN_KEY) || '')
  const userInfo = ref<UserInfo | null>(loadCachedUser())
  /** 全部已授权导航节点（含 visible=false 隐藏页，用于路由鉴权、activePath、缓存/标签/动效元数据查询） */
  const authorizedMenus = ref<MenuNode[]>([])
  const accessLoaded = ref(false)
  let loadingPromise: Promise<void> | null = null

  const isLoggedIn = computed(() => Boolean(token.value))
  const permissions = computed<string[]>(() => userInfo.value?.permissions || [])
  const roles = computed<string[]>(() => userInfo.value?.roles || [])

  /** 侧栏 / 顶栏可见导航菜单树（自动过滤 visible=false 隐藏页与空目录） */
  const userMenus = computed<MenuNode[]>(() => filterVisibleNavMenus(authorizedMenus.value))

  /** 扁平化的全部授权节点（含目录与隐藏页） */
  const flatAuthorizedNodes = computed(() => {
    const items: Array<{ node: MenuNode; group: string }> = []
    const walk = (nodes: MenuNode[], groupName: string) => {
      for (const n of nodes) {
        items.push({ node: n, group: groupName || n.menuName })
        if (n.children && n.children.length > 0) {
          walk(n.children, n.menuType === 'M' ? n.menuName : groupName)
        }
      }
    }
    walk(authorizedMenus.value, '')
    return items
  })

  /** 检查当前用户是否具备指定按钮/接口权限编码（超级管理员 * 放行全部） */
  function hasPerm(permCode?: string): boolean {
    if (!permCode) return true
    if (permissions.value.includes('*')) return true
    return permissions.value.includes(permCode)
  }

  /** 将树形导航菜单展平为叶子菜单项（含隐藏页，便于路由标题与元数据反查） */
  const flatLeafMenus = computed(() => {
    return flatAuthorizedNodes.value
      .filter(({ node }) => node.menuType === 'C' && Boolean(node.path))
      .map(({ node, group }) => ({
        id: node.id,
        title: node.menuName,
        path: node.path,
        icon: node.icon || 'Document',
        group,
        visible: node.visible !== false,
        openMode: node.openMode,
        frameSrc: node.frameSrc,
        frameLoading: node.frameLoading,
        keepAlive: node.keepAlive,
        hiddenTag: node.hiddenTag,
        fixedTag: node.fixedTag,
        activePath: node.activePath,
        extraIcon: node.extraIcon,
        redirect: node.redirect,
        enterTransition: node.enterTransition,
        leaveTransition: node.leaveTransition
      }))
  })

  /** 根据当前路由反查对应的菜单节点（精确 fullPath 优先，其次 basePath；同时支持目录 redirect 匹配） */
  function findMenuByRoute(fullPath: string, basePath?: string): MenuNode | null {
    const cleanBase = basePath || fullPath.split('?')[0]
    const exactLeaf = flatAuthorizedNodes.value.find(
      ({ node }) => node.menuType === 'C' && node.path === fullPath
    )
    if (exactLeaf) return exactLeaf.node

    const baseLeaf = flatAuthorizedNodes.value.find(
      ({ node }) =>
        node.menuType === 'C' && Boolean(node.path) && !node.path.includes('?') && node.path === cleanBase
    )
    if (baseLeaf) return baseLeaf.node

    const matchedDir = flatAuthorizedNodes.value.find(
      ({ node }) =>
        node.menuType === 'M' && Boolean(node.path) && (node.path === fullPath || node.path === cleanBase)
    )
    return matchedDir ? matchedDir.node : null
  }

  /** 按节点 ID 或路径定位菜单节点 */
  function findMenuByKey(key: string): MenuNode | null {
    if (!key) return null
    const hit = flatAuthorizedNodes.value.find(({ node }) => node.path === key || node.id === key)
    return hit ? hit.node : null
  }

  /** 按路径获取所属分组名称（用于面包屑回显） */
  function findMenuGroup(fullPath: string, basePath?: string): string {
    const cleanBase = basePath || fullPath.split('?')[0]
    const hit =
      flatAuthorizedNodes.value.find(({ node }) => node.path === fullPath) ||
      flatAuthorizedNodes.value.find(
        ({ node }) => Boolean(node.path) && !node.path.includes('?') && node.path === cleanBase
      )
    return hit ? hit.group : ''
  }

  function hasRouteAccess(fullPath: string, basePath?: string): boolean {
    if (permissions.value.includes('*')) return true
    const cleanBase = basePath || fullPath.split('?')[0]
    return flatLeafMenus.value.some(
      (m) => m.path === fullPath || (!m.path.includes('?') && m.path === cleanBase)
    )
  }

  async function applyLoginResult(res: LoginResult) {
    token.value = res.token
    localStorage.setItem(TOKEN_KEY, res.token)
    userInfo.value = {
      userId: res.userId,
      username: res.username,
      realName: res.realName,
      employeeNo: res.employeeNo,
      avatar: res.avatar,
      orgCode: res.orgCode,
      orgName: res.orgName
    }
    localStorage.setItem(USER_CACHE_KEY, JSON.stringify(userInfo.value))
    await refreshAccess()
    return res
  }

  async function login(username: string, password: string) {
    const res = await loginApi(username, password)
    return applyLoginResult(res)
  }

  async function loginExternal(provider: string, payload: Parameters<typeof externalLoginApi>[1]) {
    const res = await externalLoginApi(provider, payload)
    return applyLoginResult(res)
  }

  async function refreshAccess() {
    if (!token.value) return
    const [info, menus] = await Promise.all([fetchUserInfoApi(), fetchUserMenuTree()])
    userInfo.value = info
    authorizedMenus.value = filterRegisteredMenus(menus)
    accessLoaded.value = true
    localStorage.setItem(USER_CACHE_KEY, JSON.stringify(info))
    useTabsStore().syncMenuTabs(flatAuthorizedNodes.value.map((item) => item.node))
  }

  async function ensureAccessLoaded() {
    if (!token.value || accessLoaded.value) return
    if (!loadingPromise) {
      loadingPromise = refreshAccess().finally(() => {
        loadingPromise = null
      })
    }
    await loadingPromise
  }

  function clearSessionState() {
    closeSuperviseStream()
    token.value = ''
    userInfo.value = null
    authorizedMenus.value = []
    accessLoaded.value = false
    loadingPromise = null
    localStorage.removeItem(TOKEN_KEY)
    localStorage.removeItem(USER_CACHE_KEY)
    useTabsStore().resetTabs()
    useDictStore().clearCache()
    clearSlimMenuCache()
  }

  registerUnauthorizedCleanup(clearSessionState)

  async function logout() {
    try {
      if (token.value) await logoutApi()
    } catch {
      // ignore
    } finally {
      clearSessionState()
    }
  }

  return {
    token,
    userInfo,
    authorizedMenus,
    userMenus,
    accessLoaded,
    flatLeafMenus,
    permissions,
    roles,
    isLoggedIn,
    hasPerm,
    hasRouteAccess,
    findMenuByRoute,
    findMenuByKey,
    findMenuGroup,
    login,
    loginExternal,
    refreshAccess,
    ensureAccessLoaded,
    logout
  }
})
