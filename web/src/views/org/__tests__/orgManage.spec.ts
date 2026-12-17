import { createApp, defineComponent, h } from 'vue'
import { expect, it, vi } from 'vitest'
import { ElMessage } from 'element-plus'
import { fetchOrgPage } from '@/api/system'
import OrgManageView from '../OrgManageView.vue'

vi.mock('@/stores/user', () => ({ useUserStore: () => ({ hasPerm: () => true }) }))
vi.mock('element-plus', () => ({ ElMessage: { error: vi.fn() } }))
vi.mock('@/api/system', () => ({
  fetchOrgPage: vi.fn(),
  fetchAreaTree: vi.fn(async () => []),
  importOrgsExcel: vi.fn(),
  downloadOrgImportTemplate: vi.fn()
}))
vi.mock('@/components/common/SlimDictSelect.vue', () => ({ default: {} }))
vi.mock('@/components/common/SlimOrgTreeSelect.vue', () => ({ default: {} }))
vi.mock('@/components/common/SlimPagination.vue', () => ({ default: { render: () => null } }))
vi.mock('@/components/common/SlimExcelImportDialog.vue', () => ({ default: { render: () => null } }))

const flush = () => new Promise((resolve) => setTimeout(resolve, 0))

it('keeps the newest area response, error and loading state', async () => {
  let rejectOld!: (reason: Error) => void
  let resolveOld!: (result: { total: number; records: [] }) => void
  const fetch = vi.mocked(fetchOrgPage)
  fetch
    .mockReturnValueOnce(
      new Promise((_, reject) => {
        rejectOld = reject
      })
    )
    .mockReturnValueOnce(
      new Promise((resolve) => {
        resolveOld = resolve
      })
    )
    .mockResolvedValueOnce({ total: 23, records: [] })
    .mockRejectedValueOnce(new Error('最新查询失败'))
  const root = document.createElement('div')
  const app = createApp(OrgManageView)
  const empty = defineComponent(() => () => h('div'))
  for (const name of [
    'Button',
    'Input',
    'Table',
    'Drawer',
    'TableColumn',
    'Form',
    'FormItem',
    'Select',
    'Switch',
    'Option',
    'Tag'
  ]) {
    app.component(`El${name}`, empty)
  }
  app.component(
    'ElTree',
    defineComponent(
      (_, { emit }) =>
        () =>
          h('button', { onClick: () => emit('node-click', { id: '2', code: 'B', name: '区域B' }) })
    )
  )
  app.directive('perm', () => {})
  app.directive('loading', (element, binding) => {
    element.dataset.loading = String(binding.value)
  })
  app.mount(root)
  try {
    await flush()
    const selectArea = () => root.querySelector('button')!.click()
    selectArea()
    rejectOld(new Error('已过期'))
    await flush()
    expect(ElMessage.error).not.toHaveBeenCalled()
    expect(root.querySelector('.table-body [data-loading]')?.getAttribute('data-loading')).toBe('true')
    selectArea()
    await flush()
    resolveOld({ total: 98, records: [] })
    await flush()
    expect(root.textContent).toContain('共 23 条')
    expect(fetch).toHaveBeenLastCalledWith(expect.objectContaining({ areaCode: 'B', pageNum: 1 }))
    selectArea()
    await flush()
    expect(ElMessage.error).toHaveBeenCalledWith('最新查询失败')
    expect(root.querySelector('.table-body [data-loading]')?.getAttribute('data-loading')).toBe('false')
  } finally {
    app.unmount()
  }
})
