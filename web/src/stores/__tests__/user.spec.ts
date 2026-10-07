import { beforeEach, describe, expect, it } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import type { MenuNode } from '@/api/system'
import { useUserStore } from '../user'

function makeNode(partial: Partial<MenuNode> & { id: string; menuName: string }): MenuNode {
  return {
    moduleCode: 'SYS',
    parentId: '0',
    menuType: 'C',
    path: '',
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

describe('user store access & menu metadata', () => {
  beforeEach(() => {
    localStorage.clear()
    sessionStorage.clear()
    setActivePinia(createPinia())
  })

  it('evaluates explicit and wildcard permissions accurately', () => {
    const store = useUserStore()
    store.userInfo = {
      userId: 'u1',
      username: 'auditor',
      realName: '审计员',
      permissions: ['sys:post:list', 'sys:user:list']
    }

    expect(store.hasPerm()).toBe(true)
    expect(store.hasPerm('sys:post:list')).toBe(true)
    expect(store.hasPerm('sys:post:delete')).toBe(false)

    store.userInfo = {
      userId: '1',
      username: 'admin',
      realName: '管理员',
      permissions: ['*']
    }
    expect(store.hasPerm('any:perm:code')).toBe(true)
  })

  it('hides visible=false routes from nav tree while keeping route lookup & activePath', () => {
    const store = useUserStore()
    store.userInfo = {
      userId: 'u2',
      username: 'ops',
      realName: '运维',
      permissions: ['sys:post:list']
    }
    store.authorizedMenus = [
      makeNode({
        id: '2',
        menuName: '组织与用户',
        menuType: 'M',
        path: '/orgUser',
        children: [
          makeNode({
            id: '205',
            parentId: '2',
            menuName: '岗位管理',
            path: '/orgUser/post',
            visible: true
          }),
          makeNode({
            id: '206',
            parentId: '2',
            menuName: '岗位详情',
            path: '/orgUser/post/detail',
            visible: false,
            activePath: '/orgUser/post'
          })
        ]
      })
    ]

    expect(store.userMenus).toHaveLength(1)
    expect(store.userMenus[0].children.map((c) => c.path)).toEqual(['/orgUser/post'])

    const hiddenMeta = store.findMenuByRoute('/orgUser/post/detail?id=9', '/orgUser/post/detail')
    expect(hiddenMeta?.activePath).toBe('/orgUser/post')
    expect(store.findMenuGroup('/orgUser/post/detail')).toBe('组织与用户')
    expect(store.hasRouteAccess('/orgUser/post/detail')).toBe(true)
    expect(store.hasRouteAccess('/perm/role')).toBe(false)
  })
})
