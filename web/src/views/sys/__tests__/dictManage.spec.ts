import { afterEach, expect, it, vi } from 'vitest'
import { createApp, defineComponent, h, nextTick } from 'vue'
import { ElMessage } from 'element-plus'
import {
  deleteDictDataApi,
  deleteDictTypeApi,
  fetchDictDataList,
  fetchDictTypePage,
  type DictDataRecord,
  type DictTypeRecord
} from '@/api/system'
import DictManageView from '../DictManageView.vue'

vi.mock('@/api/system', () => ({
  fetchDictTypePage: vi.fn(),
  fetchDictDataList: vi.fn(),
  deleteDictDataApi: vi.fn(),
  deleteDictTypeApi: vi.fn()
}))
const confirmDelete = vi.hoisted(() => vi.fn<() => Promise<void>>())
vi.mock('element-plus', () => ({
  ElMessage: { error: vi.fn(), success: vi.fn() },
  ElMessageBox: { confirm: confirmDelete }
}))
vi.mock('@/stores/dict', () => ({ useDictStore: () => ({ clearCache: vi.fn() }) }))
vi.mock('@/components/common/SlimPagination.vue', () => ({ default: { render: () => null } }))
vi.mock('@/components/common/SlimTableToolbar.vue', () => ({ default: { render: () => null } }))
const edit = vi.hoisted(() => vi.fn())
vi.mock('../components/DictDataDrawer.vue', () => ({
  default: { render: () => null, methods: { openEdit: edit } }
}))
vi.mock('../components/DictTypeDrawer.vue', () => ({ default: { render: () => null } }))

const flush = () => new Promise((resolve) => setTimeout(resolve, 0))
const type = (id: string) => ({ id, dictType: id, dictName: id }) as DictTypeRecord
const item = (id: string) => ({ id: `item${id}`, dictType: id, dictLabel: id }) as DictDataRecord
const page = (...ids: string[]) => ({ records: ids.map(type), total: ids.length })
const types = vi.mocked(fetchDictTypePage)
const items = vi.mocked(fetchDictDataList)
let unmount: () => void
afterEach(() => {
  unmount()
  vi.resetAllMocks()
})

function mount() {
  types.mockResolvedValue(page('A', 'B', 'C'))
  items.mockImplementation(async (id) => [item(id)])
  const root = document.createElement('div')
  const app = createApp(DictManageView)
  for (const name of ['Button', 'TableColumn', 'Input', 'Tag']) {
    app.component(`El${name}`, { render: () => null })
  }
  app.component(
    'ElTable',
    defineComponent({
      props: ['data'],
      render() {
        return h('div', this.data.map((row: DictTypeRecord) => row.id).join(','))
      }
    })
  )
  app.directive('perm', () => {})
  app.directive('loading', (element, binding) => {
    element.dataset.loading = String(binding.value)
  })
  const view = app.mount(root)
  unmount = () => app.unmount()
  const state = (
    view.$ as unknown as {
      setupState: {
        typePageNum: number
        typeList: DictTypeRecord[]
        dataList: DictDataRecord[]
        handleCurrentTypeChange: (row: DictTypeRecord) => void
        loadTypes: () => Promise<void>
        openEditData: (row: DictDataRecord) => void
        handleDeleteData: (row: DictDataRecord) => Promise<void>
        handleDeleteType: (row: DictTypeRecord) => Promise<void>
      }
    }
  ).setupState
  const select = (index: number) => state.handleCurrentTypeChange(state.typeList[index])
  const changePage = (num: number) => {
    state.typePageNum = num
    return state.loadTypes()
  }
  return { root, state, select, changePage }
}

it('switches during the initial item load and ignores late results and errors', async () => {
  let finish!: (rows: DictDataRecord[]) => void
  let fail!: (error: Error) => void
  items.mockReturnValueOnce(new Promise((resolve) => (finish = resolve)))
  items.mockReturnValueOnce(new Promise((_, reject) => (fail = reject)))
  const { root, select } = mount()
  await flush()
  select(1)
  select(2)
  await flush()
  expect(root.textContent).toContain('itemC')
  finish([item('A')])
  fail(new Error('过期'))
  await flush()
  expect(root.textContent).toContain('itemC')
  expect(ElMessage.error).not.toHaveBeenCalled()
})

it('clears stale items immediately, including after a failed switch or page load', async () => {
  const { root, state, select, changePage } = mount()
  await flush()
  const old = state.dataList[0]
  items.mockRejectedValueOnce(new Error('明细失败'))
  select(1)
  state.openEditData(old)
  await state.handleDeleteData(old)
  await flush()
  expect(edit).not.toHaveBeenCalled()
  expect(confirmDelete).not.toHaveBeenCalled()
  expect(state.dataList).toEqual([])
  expect(ElMessage.error).toHaveBeenCalledWith('明细失败')
  types.mockRejectedValueOnce(new Error('类型失败'))
  await changePage(2)
  expect(state.typeList).toEqual([])
  expect(root.textContent).toContain('共 0 条')
})

it('invalidates previous pages and their in-flight details even on an empty page', async () => {
  let finishPage!: (result: ReturnType<typeof page>) => void
  let finishItems!: (rows: DictDataRecord[]) => void
  items.mockReturnValueOnce(new Promise((resolve) => (finishItems = resolve)))
  const { root, state, changePage } = mount()
  await flush()
  types.mockReturnValueOnce(new Promise((resolve) => (finishPage = resolve))).mockResolvedValueOnce(page())
  const old = changePage(2)
  await changePage(3)
  finishPage(page('old'))
  finishItems([item('A')])
  await old
  await nextTick()
  expect(state.typeList).toEqual([])
  expect(state.dataList).toEqual([])
  expect(root.querySelector('[data-loading=true]')).toBeNull()
})

it('discards pending delete confirmations when switching type or page', async () => {
  const { state, select, changePage } = mount()
  await flush()
  let accept!: () => void
  confirmDelete.mockImplementation(() => new Promise((resolve) => (accept = resolve)))
  state.openEditData(state.dataList[0])
  expect(edit).toHaveBeenCalledOnce()
  const removeItem = state.handleDeleteData(state.dataList[0])
  select(1)
  accept()
  await removeItem
  expect(deleteDictDataApi).not.toHaveBeenCalled()
  const removeType = state.handleDeleteType(state.typeList[1])
  await changePage(2)
  accept()
  await removeType
  expect(deleteDictTypeApi).not.toHaveBeenCalled()
})
