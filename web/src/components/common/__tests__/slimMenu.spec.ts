import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createApp, h, nextTick, reactive, type App } from 'vue'
import ElementPlus from 'element-plus'
import { TopRight } from '@element-plus/icons-vue'
import type { MenuNode } from '@/api/system'

const mocks = vi.hoisted(() => ({
  push: vi.fn(),
  fetchUserMenuTree: vi.fn(),
  route: { path: '/table', fullPath: '/table?key=demo:user:list' }
}))

vi.mock('vue-router', () => ({
  useRoute: () => mocks.route,
  useRouter: () => ({ push: mocks.push })
}))

vi.mock('@/api/system', () => ({
  fetchUserMenuTree: (...args: unknown[]) => mocks.fetchUserMenuTree(...args)
}))

import SlimMenu, { clearSlimMenuCache } from '../SlimMenu.vue'

function makeNode(partial: Partial<MenuNode> & Pick<MenuNode, 'id' | 'menuType' | 'menuName'>): MenuNode {
  return {
    moduleCode: 'portal_demo',
    parentId: '0',
    path: '',
    component: '',
    icon: '',
    openMode: 'INTERNAL',
    frameSrc: '',
    frameLoading: false,
    keepAlive: true,
    hiddenTag: false,
    fixedTag: false,
    activePath: '',
    showParent: true,
    extraIcon: '',
    redirect: '',
    enterTransition: '',
    leaveTransition: '',
    permCode: '',
    sortNo: 1,
    visible: true,
    disabled: false,
    children: [],
    ...partial
  }
}

const sampleMenus: MenuNode[] = [
  makeNode({
    id: '9000',
    menuType: 'M',
    menuName: '业务台账',
    path: '/portal/list',
    children: [
      makeNode({
        id: '9001',
        parentId: '9000',
        menuType: 'C',
        menuName: '用户台账列表',
        path: '/table?key=demo:user:list',
        openMode: 'INTERNAL',
        children: [
          makeNode({
            id: '90011',
            parentId: '9001',
            menuType: 'F',
            menuName: '导出按钮'
          })
        ]
      })
    ]
  }),
  makeNode({
    id: '9100',
    menuType: 'M',
    menuName: '外部集成',
    path: '/portal/ext',
    children: [
      makeNode({
        id: '9101',
        parentId: '9100',
        menuType: 'C',
        menuName: 'Vue 官方文档',
        path: '/iframe/9101',
        openMode: 'IFRAME',
        frameSrc: 'https://cn.vuejs.org/'
      }),
      makeNode({
        id: '9102',
        parentId: '9100',
        menuType: 'C',
        menuName: 'Element Plus 文档',
        path: 'https://element-plus.org/zh-CN/',
        openMode: 'BLANK'
      })
    ]
  })
]

async function flush() {
  await Promise.resolve()
  await nextTick()
  await Promise.resolve()
  await nextTick()
}

let mountedApp: App | null = null
let hostEl: HTMLElement | null = null

function mountMenu(propsState: Record<string, unknown>, onSelect?: (node: MenuNode, index: string) => void) {
  hostEl = document.createElement('div')
  document.body.appendChild(hostEl)
  const app = createApp({
    render: () =>
      h(SlimMenu, {
        ...propsState,
        onSelect
      })
  })
  app.use(ElementPlus)
  app.component('TopRight', TopRight)
  app.mount(hostEl)
  mountedApp = app
  return hostEl
}

describe('SlimMenu', () => {
  beforeEach(() => {
    clearSlimMenuCache()
    mocks.push.mockReset()
    mocks.fetchUserMenuTree.mockReset()
    mocks.route.path = '/table'
    mocks.route.fullPath = '/table?key=demo:user:list'
  })

  afterEach(() => {
    mountedApp?.unmount()
    mountedApp = null
    hostEl?.remove()
    hostEl = null
  })

  it('按 moduleCode 自动拉取菜单并支持横版与竖版切换', async () => {
    mocks.fetchUserMenuTree.mockResolvedValueOnce(sampleMenus)
    const state = reactive<{ moduleCode: string; mode: 'horizontal' | 'vertical'; surface: 'card' }>({
      moduleCode: 'portal_demo',
      mode: 'horizontal',
      surface: 'card'
    })
    const el = mountMenu(state)
    await flush()

    expect(mocks.fetchUserMenuTree).toHaveBeenCalledWith('portal_demo')
    expect(el.querySelector('.slim-menu-shell.is-horizontal.surface-card')).not.toBeNull()
    expect(el.querySelector('.slim-top-menu')).not.toBeNull()
    expect(el.textContent).toContain('业务台账')
    expect(el.textContent).toContain('外部集成')
    expect(el.textContent).not.toContain('导出按钮')

    state.mode = 'vertical'
    await flush()
    expect(el.querySelector('.slim-menu-shell.is-vertical')).not.toBeNull()
    expect(el.querySelector('.slim-side-menu')).not.toBeNull()
  })

  it('点击外链新窗口打开、站内列表自动路由跳转，并支持 autoNavigate=false 受控模式', async () => {
    const openSpy = vi.spyOn(window, 'open').mockImplementation(() => null)
    const selected: Array<{ node: MenuNode; index: string }> = []
    const state = reactive<{ menus: MenuNode[]; mode: 'vertical'; autoNavigate: boolean }>({
      menus: sampleMenus,
      mode: 'vertical',
      autoNavigate: true
    })
    const el = mountMenu(state, (node, index) => selected.push({ node, index }))
    await flush()

    const findItemByText = (label: string) =>
      Array.from(el.querySelectorAll<HTMLElement>('.el-menu-item')).find((n) =>
        n.textContent?.includes(label)
      )

    const blankItem = findItemByText('Element Plus 文档')
    expect(blankItem).toBeTruthy()
    blankItem!.click()
    await flush()
    expect(openSpy).toHaveBeenCalledWith('https://element-plus.org/zh-CN/', '_blank', 'noopener,noreferrer')
    expect(mocks.push).not.toHaveBeenCalled()

    const listItem = findItemByText('用户台账列表')
    expect(listItem).toBeTruthy()
    listItem!.click()
    await flush()
    expect(mocks.push).toHaveBeenCalledWith('/table?key=demo:user:list')

    mocks.push.mockReset()
    state.autoNavigate = false
    await flush()
    const iframeItem = findItemByText('Vue 官方文档')
    expect(iframeItem).toBeTruthy()
    iframeItem!.click()
    await flush()
    expect(mocks.push).not.toHaveBeenCalled()
    expect(selected[selected.length - 1]?.node.frameSrc).toBe('https://cn.vuejs.org/')

    openSpy.mockRestore()
  })
})
