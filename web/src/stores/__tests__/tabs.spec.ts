import { beforeEach, describe, expect, it } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import type { MenuNode } from '@/api/system'
import { useTabsStore } from '../tabs'

function mockMenu(partial: Partial<MenuNode> & { id: string; menuName: string; path: string }): MenuNode {
  return {
    moduleCode: 'SYS',
    parentId: '0',
    menuType: 'C',
    component: '',
    icon: 'Document',
    permCode: '',
    sortNo: 1,
    visible: true,
    disabled: false,
    openMode: 'INTERNAL',
    frameSrc: '',
    frameLoading: true,
    keepAlive: true,
    hiddenTag: false,
    fixedTag: false,
    showParent: true,
    activePath: '',
    extraIcon: '',
    redirect: '',
    enterTransition: '',
    leaveTransition: '',
    children: [],
    ...partial
  }
}

describe('tabs store', () => {
  beforeEach(() => {
    sessionStorage.clear()
    setActivePinia(createPinia())
  })

  it('starts with affixed /home tab and ignores hidden/auth routes', () => {
    const store = useTabsStore()
    expect(store.tabs).toHaveLength(1)
    expect(store.tabs[0].path).toBe('/home')
    expect(store.tabs[0].affix).toBe(true)

    store.addTab('/login', '登录')
    store.addTab('/hidden/detail', '详情页', { hiddenTag: true })
    expect(store.tabs).toHaveLength(1)
  })

  it('syncs fixedTag, hiddenTag and iframe metadata from authorized menus', () => {
    const store = useTabsStore()
    store.addTab('/sys/secret', '隐藏页')
    store.addTab('/docs/api', '接口文档')

    store.syncMenuTabs([
      mockMenu({ id: '1', menuName: '岗位管理', path: '/orgUser/post', fixedTag: true }),
      mockMenu({ id: '2', menuName: '隐藏页', path: '/sys/secret', hiddenTag: true }),
      mockMenu({
        id: '3',
        menuName: '接口文档',
        path: '/docs/api',
        openMode: 'IFRAME',
        frameSrc: 'https://example.com/docs',
        keepAlive: false
      })
    ])

    expect(store.hasPath('/sys/secret')).toBe(false)
    expect(store.tabs[1].path).toBe('/orgUser/post')
    expect(store.tabs[1].affix).toBe(true)

    const iframeTab = store.tabs.find((t) => t.path === '/docs/api')
    expect(iframeTab?.isIframe).toBe(true)
    expect(iframeTab?.frameSrc).toBe('https://example.com/docs')
    expect(iframeTab?.keepAlive).toBe(false)
    expect(store.openIframeTabs).toHaveLength(1)
  })

  it('protects affixed tabs across remove/closeLeft/closeRight/closeOthers/closeAll', () => {
    const store = useTabsStore()
    store.addTab('/orgUser/post', '岗位管理', { fixedTag: true })
    store.addTab('/orgUser/user', '用户管理')
    store.addTab('/perm/role', '角色管理')
    store.addTab('/log/oper', '操作日志')

    expect(store.removeTab('/home')).toBeNull()
    expect(store.removeTab('/orgUser/post')).toBeNull()

    store.closeLeft('/perm/role')
    expect(store.tabs.map((t) => t.path)).toEqual(['/home', '/orgUser/post', '/perm/role', '/log/oper'])

    store.closeRight('/perm/role')
    expect(store.tabs.map((t) => t.path)).toEqual(['/home', '/orgUser/post', '/perm/role'])

    const revBefore = store.getTabRev('/perm/role')
    store.triggerRefresh('/perm/role')
    expect(store.getTabRev('/perm/role')).toBeGreaterThan(revBefore)

    const fallback = store.closeAll()
    expect(fallback).toBe('/home')
    expect(store.tabs.map((t) => t.path)).toEqual(['/home', '/orgUser/post'])
  })
})
