import { afterEach, expect, it, vi } from 'vitest'
import { createApp, defineComponent, h, nextTick } from 'vue'
import { ElMessage, ElTree } from 'element-plus'
import {
  assignRoleMenusApi,
  fetchMenuTreeByModules,
  fetchRoleMenuIds,
  type MenuNode,
  type RoleRecord
} from '@/api/system'
import RolePermDrawer from '../components/RolePermDrawer.vue'

vi.mock('@/api/system', () => ({
  assignRoleMenusApi: vi.fn(),
  fetchMenuTreeByModules: vi.fn(),
  fetchRoleMenuIds: vi.fn()
}))

let unmount: () => void
afterEach(() => {
  unmount()
  vi.resetAllMocks()
})

function mount() {
  vi.spyOn(ElMessage, 'success').mockImplementation(vi.fn())
  vi.spyOn(ElMessage, 'error').mockImplementation(vi.fn())
  vi.mocked(fetchMenuTreeByModules).mockResolvedValue([
    {
      moduleCode: 'admin',
      moduleName: '后台',
      disabled: false,
      menus: [
        {
          id: 'menu',
          menuName: '菜单',
          menuType: 'C',
          children: ['add', 'edit'].map((id) => ({ id, menuName: id, menuType: 'F' }) as MenuNode)
        } as MenuNode
      ]
    }
  ])
  vi.mocked(fetchRoleMenuIds).mockResolvedValue(['menu'])
  const root = document.createElement('div')
  document.body.append(root)
  const app = createApp(RolePermDrawer)
  app.component('ElTree', ElTree)
  app.component(
    'ElDrawer',
    defineComponent({
      props: ['modelValue'],
      render() {
        return this.modelValue ? h('div', [this.$slots.default?.(), this.$slots.footer?.()]) : null
      }
    })
  )
  app.component('ElTag', { render: () => null })
  app.component('ElEmpty', { render: () => null })
  app.component(
    'ElButton',
    defineComponent(
      (_, { slots }) =>
        () =>
          h('button', slots.default?.())
    )
  )
  const drawer = app.mount(root) as InstanceType<typeof RolePermDrawer>
  unmount = () => {
    app.unmount()
    root.remove()
  }
  const open = (id: string) => drawer.open({ id, roleName: id } as RoleRecord)
  const click = (text: string) =>
    [...root.querySelectorAll('button')].find((btn) => btn.textContent === text)!.click()
  const boxes = () => [...root.querySelectorAll<HTMLInputElement>('input[type=checkbox]')]
  return { open, click, boxes, root }
}

it('round-trips a menu without granting newly added buttons, and allows explicit removal', async () => {
  const { open, click, boxes } = mount()
  await open('A')
  await nextTick()
  expect(boxes().map((box) => box.checked)).toEqual([true, false, false])
  click('保存')
  expect(assignRoleMenusApi).toHaveBeenCalledWith('A', ['menu'])
  await nextTick()
  await open('B')
  await nextTick()
  boxes()[0].click()
  await nextTick()
  await nextTick()
  expect(boxes().map((box) => box.checked)).toEqual([false, false, false])
  click('保存')
  expect(assignRoleMenusApi).toHaveBeenCalledWith('B', [])
})

it('retains partial button grants, derives parents and supports clearing a module', async () => {
  const { open, click, boxes } = mount()
  vi.mocked(fetchRoleMenuIds).mockResolvedValue(['menu', 'edit'])
  await open('A')
  await nextTick()
  expect(boxes().map((box) => box.checked)).toEqual([false, false, true])
  click('保存')
  expect(new Set(vi.mocked(assignRoleMenusApi).mock.calls[0][1])).toEqual(new Set(['edit', 'menu']))
  await nextTick()
  await open('B')
  click('清空本模块')
  click('保存')
  expect(assignRoleMenusApi).toHaveBeenCalledWith('B', [])
})

it('never saves an old tree while loading, after failure or after closing', async () => {
  const { open, click, boxes } = mount()
  await open('A')
  let reject!: (error: Error) => void
  vi.mocked(fetchRoleMenuIds).mockReturnValueOnce(new Promise((_, fail) => (reject = fail)))
  const pending = open('B')
  await nextTick()
  expect(boxes()).toHaveLength(0)
  click('保存')
  reject(new Error('加载失败'))
  await pending
  click('保存')
  await open('C')
  click('取消')
  click('保存')
  expect(assignRoleMenusApi).not.toHaveBeenCalled()
})

it('ignores obsolete role loads and saves even when reopened on the same role', async () => {
  const { open, click, boxes, root } = mount()
  let finishLoad!: (ids: string[]) => void
  let finishSave!: () => void
  vi.mocked(fetchRoleMenuIds).mockReturnValueOnce(new Promise((resolve) => (finishLoad = resolve)))
  vi.mocked(assignRoleMenusApi).mockReturnValueOnce(new Promise((resolve) => (finishSave = resolve)))
  const pending = open('A')
  await open('B')
  finishLoad(['edit'])
  await pending
  await nextTick()
  expect(boxes()[2].checked).toBe(false)
  click('保存')
  click('保存')
  expect(assignRoleMenusApi).toHaveBeenCalledTimes(1)
  await open('B')
  finishSave()
  await nextTick()
  await nextTick()
  expect(root.textContent).toContain('保存')
  expect(ElMessage.success).not.toHaveBeenCalled()
})
