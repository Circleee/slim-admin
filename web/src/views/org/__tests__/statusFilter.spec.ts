import { createApp, defineComponent, h } from 'vue'
import { expect, it, vi } from 'vitest'
import { exportUsersExcel, fetchPostPage, fetchUserPage } from '@/api/system'
import UserManageView from '@/views/user/UserManageView.vue'
import PostManageView from '../PostManageView.vue'

vi.mock('@/stores/user', () => ({ useUserStore: () => ({}) }))
vi.mock('element-plus', () => ({ ElMessage: { success: vi.fn(), error: vi.fn() } }))
vi.mock('@/api/system', () => ({
  fetchPostPage: vi.fn(),
  fetchUserPage: vi.fn(),
  exportUsersExcel: vi.fn(),
  fetchPostOptions: vi.fn(async () => []),
  fetchRoleList: vi.fn(async () => [])
}))
vi.mock('@/components/common/SlimPageShell.vue', () => ({
  default: { template: '<div><slot name="filter" /><slot name="toolbar" /></div>' }
}))
vi.mock('@/components/common/SlimOrgTreeSelect.vue', () => ({ default: { render: () => null } }))
vi.mock('@/components/common/SlimDictSelect.vue', () => ({ default: {} }))
vi.mock('@/components/common/SlimExcelImportDialog.vue', () => ({ default: {} }))

it.each(['user', 'post'])('sends only explicit %s status selections on search and export', async (kind) => {
  const users = kind === 'user'
  const app = createApp(users ? UserManageView : PostManageView)
  const root = document.createElement('div')
  let choose!: (value?: string | null) => void
  app.component(
    'ElSelect',
    defineComponent((_, { emit }) => {
      choose = (value) => emit('update:modelValue', value)
      return () => null
    })
  )
  app.component(
    'ElButton',
    defineComponent(
      (_, { slots }) =>
        () =>
          h('button', slots.default?.())
    )
  )
  for (const name of [
    'Input',
    'Option',
    'Table',
    'TableColumn',
    'Drawer',
    'Form',
    'FormItem',
    'Switch',
    'Tag',
    'Dialog',
    'CheckboxGroup',
    'Checkbox',
    'RadioGroup',
    'RadioButton',
    'InputNumber'
  ]) {
    app.component(`El${name}`, { render: () => null })
  }
  app.directive('perm', () => {})
  app.directive('copy', () => {})
  app.directive('loading', () => {})
  app.mount(root)
  try {
    const click = (text: string) =>
      [...root.querySelectorAll('button')].find((btn) => btn.textContent === text)!.click()
    for (const value of ['true', 'false', undefined, null, '', 'other']) {
      choose(value)
      click('查询')
      if (users) click('导出')
      for (const request of users ? [fetchUserPage, exportUsersExcel] : [fetchPostPage]) {
        const params = vi.mocked(request).mock.calls.at(-1)![0]
        if (value === 'true' || value === 'false') expect(params.disabled).toBe(value === 'true')
        else expect(params).not.toHaveProperty('disabled')
      }
    }
  } finally {
    app.unmount()
  }
})
