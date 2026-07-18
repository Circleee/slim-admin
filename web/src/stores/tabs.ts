import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import type { MenuNode } from '@/api/system'

export interface TabRecord {
  path: string
  title: string
  affix?: boolean
  keepAlive?: boolean
  isIframe?: boolean
  frameSrc?: string
  frameLoading?: boolean
  rev: number
}

export interface AddTabOptions {
  fixedTag?: boolean
  hiddenTag?: boolean
  keepAlive?: boolean
  isIframe?: boolean
  frameSrc?: string
  frameLoading?: boolean
}

const TABS_STORAGE_KEY = 'slim-admin-open-tabs'
const IGNORED_PREFIXES = ['/login', '/403', '/404']

let revSeq = 1
function nextRev() {
  revSeq += 1
  return revSeq
}

function defaultTabs(): TabRecord[] {
  return [{ path: '/home', title: '系统首页', affix: true, keepAlive: true, rev: 1 }]
}

function loadInitialTabs(): TabRecord[] {
  try {
    const raw = sessionStorage.getItem(TABS_STORAGE_KEY)
    if (!raw) return defaultTabs()
    const parsed = JSON.parse(raw) as Array<Partial<TabRecord>>
    if (!Array.isArray(parsed) || parsed.length === 0) return defaultTabs()
    const list: TabRecord[] = []
    for (const item of parsed) {
      if (!item?.path || IGNORED_PREFIXES.some((p) => item.path!.startsWith(p))) continue
      if (list.some((t) => t.path === item.path)) continue
      list.push({
        path: item.path,
        title: item.title || '页面',
        affix: Boolean(item.affix) || item.path === '/home',
        keepAlive: item.keepAlive !== false,
        isIframe: Boolean(item.isIframe),
        frameSrc: item.frameSrc || '',
        frameLoading: item.frameLoading !== false,
        rev: nextRev()
      })
    }
    if (!list.some((t) => t.path === '/home')) {
      list.unshift({ path: '/home', title: '系统首页', affix: true, keepAlive: true, rev: nextRev() })
    }
    return list
  } catch {
    return defaultTabs()
  }
}

export const useTabsStore = defineStore('tabs', () => {
  const tabs = ref<TabRecord[]>(loadInitialTabs())

  /** 当前已打开的内嵌 iframe 页签（用于在主布局内保持 DOM 存活，切换 Tab 不重载） */
  const openIframeTabs = computed(() => tabs.value.filter((t) => t.isIframe && Boolean(t.frameSrc)))

  function persist() {
    try {
      const compact = tabs.value.map(
        ({ path, title, affix, keepAlive, isIframe, frameSrc, frameLoading }) => ({
          path,
          title,
          affix,
          keepAlive,
          isIframe,
          frameSrc,
          frameLoading
        })
      )
      sessionStorage.setItem(TABS_STORAGE_KEY, JSON.stringify(compact))
    } catch {
      // ignore storage quota errors
    }
  }

  function addTab(fullPath: string, title: string, options?: AddTabOptions) {
    if (!fullPath) return
    if (options?.hiddenTag) return
    const basePath = fullPath.split('?')[0]
    if (IGNORED_PREFIXES.some((p) => basePath === p || basePath.startsWith(p + '/'))) return
    const existing = tabs.value.find((t) => t.path === fullPath)
    if (existing) {
      let dirty = false
      if (title && existing.title !== title && fullPath !== '/home') {
        existing.title = title
        dirty = true
      }
      if (options?.fixedTag && !existing.affix) {
        existing.affix = true
        dirty = true
      }
      if (options?.keepAlive !== undefined && existing.keepAlive !== options.keepAlive) {
        existing.keepAlive = options.keepAlive
        dirty = true
      }
      if (options?.isIframe !== undefined) {
        existing.isIframe = options.isIframe
        existing.frameSrc = options.frameSrc || ''
        existing.frameLoading = options.frameLoading !== false
        dirty = true
      }
      if (dirty) persist()
      return
    }
    tabs.value.push({
      path: fullPath,
      title,
      affix: Boolean(options?.fixedTag) || fullPath === '/home',
      keepAlive: options?.keepAlive !== false,
      isIframe: Boolean(options?.isIframe),
      frameSrc: options?.frameSrc || '',
      frameLoading: options?.frameLoading !== false,
      rev: nextRev()
    })
    persist()
  }

  /** 根据用户已授权菜单配置同步固定标签页（fixedTag）、隐藏标签页（hiddenTag）与 iframe/缓存元信息 */
  function syncMenuTabs(nodes: MenuNode[]) {
    const leafByPath = new Map<string, MenuNode>()
    for (const n of nodes) {
      if (n.menuType === 'C' && n.path && n.openMode !== 'BLANK') {
        leafByPath.set(n.path, n)
      }
    }

    // 1. 清理已被配置为 hiddenTag 的历史页签，并同步已有页签的 affix / keepAlive / iframe 元数据
    const nextList: TabRecord[] = []
    for (const tab of tabs.value) {
      const matched = leafByPath.get(tab.path)
      if (matched?.hiddenTag) continue
      if (matched) {
        nextList.push({
          ...tab,
          title: tab.path === '/home' ? tab.title : matched.menuName || tab.title,
          affix: tab.path === '/home' || Boolean(matched.fixedTag),
          keepAlive: matched.keepAlive !== false,
          isIframe: matched.openMode === 'IFRAME' && Boolean(matched.frameSrc),
          frameSrc: matched.openMode === 'IFRAME' ? matched.frameSrc : '',
          frameLoading: matched.frameLoading !== false
        })
      } else {
        nextList.push(tab)
      }
    }

    // 2. 自动常驻所有配置了 fixedTag=true（且未隐藏标签）的已授权菜单，排在 /home 之后
    const fixedNodes = nodes.filter(
      (n) => n.menuType === 'C' && n.fixedTag && !n.hiddenTag && n.openMode !== 'BLANK' && Boolean(n.path)
    )
    let insertAt = nextList.findIndex((t) => t.path === '/home') + 1
    if (insertAt <= 0) insertAt = 0
    for (const n of fixedNodes) {
      if (nextList.some((t) => t.path === n.path)) continue
      nextList.splice(insertAt, 0, {
        path: n.path,
        title: n.menuName,
        affix: true,
        keepAlive: n.keepAlive !== false,
        isIframe: n.openMode === 'IFRAME' && Boolean(n.frameSrc),
        frameSrc: n.openMode === 'IFRAME' ? n.frameSrc : '',
        frameLoading: n.frameLoading !== false,
        rev: nextRev()
      })
      insertAt += 1
    }

    tabs.value = nextList
    persist()
  }

  function getTabRev(fullPath: string): number {
    const hit = tabs.value.find((t) => t.path === fullPath)
    return hit ? hit.rev : 0
  }

  function triggerRefresh(targetPath?: string) {
    if (targetPath) {
      const hit = tabs.value.find((t) => t.path === targetPath)
      if (hit) {
        hit.rev = nextRev()
      }
      return
    }
    tabs.value.forEach((t) => {
      t.rev = nextRev()
    })
  }

  function removeTab(path: string): string | null {
    const idx = tabs.value.findIndex((t) => t.path === path)
    if (idx === -1 || tabs.value[idx].affix) return null
    tabs.value.splice(idx, 1)
    persist()
    const fallback = tabs.value[Math.max(idx - 1, 0)]
    return fallback ? fallback.path : '/home'
  }

  function closeLeft(path: string) {
    const idx = tabs.value.findIndex((t) => t.path === path)
    if (idx <= 0) return
    tabs.value = tabs.value.filter((t, i) => i >= idx || t.affix)
    persist()
  }

  function closeRight(path: string) {
    const idx = tabs.value.findIndex((t) => t.path === path)
    if (idx === -1) return
    tabs.value = tabs.value.filter((t, i) => i <= idx || t.affix)
    persist()
  }

  function closeOthers(path: string) {
    tabs.value = tabs.value.filter((t) => t.path === path || t.affix)
    persist()
  }

  function closeAll(): string {
    tabs.value = tabs.value.filter((t) => t.affix)
    persist()
    return tabs.value[0]?.path || '/home'
  }

  function resetTabs() {
    tabs.value = [{ path: '/home', title: '系统首页', affix: true, keepAlive: true, rev: nextRev() }]
    try {
      sessionStorage.removeItem(TABS_STORAGE_KEY)
    } catch {
      // ignore
    }
  }

  function hasPath(path: string): boolean {
    return tabs.value.some((t) => t.path === path)
  }

  return {
    tabs,
    openIframeTabs,
    addTab,
    syncMenuTabs,
    getTabRev,
    triggerRefresh,
    removeTab,
    closeLeft,
    closeRight,
    closeOthers,
    closeAll,
    resetTabs,
    hasPath
  }
})
