import { afterEach, expect, it, vi } from 'vitest'
import { createApp, defineComponent, h, nextTick, reactive } from 'vue'
import { ElMessage } from 'element-plus'
import {
  executeFlowActionApi,
  fetchFlowInstanceDetail,
  fetchFlowTodoPage,
  previewNextNodeApi,
  type InstanceDetailView,
  type PreviewNextResult
} from '@/api/flow'
import FlowCenterListView from '@/views/flow/FlowCenterListView.vue'
import FaFlowPanel from '../FaFlowPanel.vue'
import FlowInstanceDrawer from '../FlowInstanceDrawer.vue'

vi.mock('@/api/flow', () => ({
  fetchFlowInstanceDetail: vi.fn(),
  previewNextNodeApi: vi.fn(async () => ({ selectMode: 'AUTO' })),
  executeFlowActionApi: vi.fn(),
  fetchFlowTodoPage: vi.fn()
}))
vi.mock('vue-router', () => ({ useRoute: () => ({ meta: { centerMode: 'todo' } }) }))
vi.mock('@/components/common/FaPageShell.vue', () => ({ default: { template: '<div><slot /></div>' } }))
const confirmAction = vi.hoisted(() => vi.fn<() => Promise<void>>())
vi.mock('element-plus', () => ({
  ElMessage: { error: vi.fn(), success: vi.fn(), warning: vi.fn() },
  ElMessageBox: { confirm: confirmAction }
}))
vi.mock('../FaFlowTimeline.vue', () => ({ default: { render: () => null, methods: { reload: vi.fn() } } }))
vi.mock('@/components/common/FaDialogPicker.vue', () => ({
  default: {
    props: ['multiple'],
    template: `<div><button class="pick" @click="$emit('update:modelValue', multiple ? ['1', '2'] : '1')" />
      <button class="clear" @click="$emit('update:modelValue', multiple ? [] : '')" /></div>`
  }
}))
vi.mock('@/components/common/FaUpload.vue', () => ({ default: { render: () => null } }))

function detail(instanceId: string, taskId = instanceId) {
  return {
    instanceId,
    myActiveTask: {
      taskId,
      nodeName: `任务${taskId}`,
      buttons: [
        { code: 'AGREE', label: '同意' },
        { code: 'RETURN', label: '退回' },
        { code: 'AGREE_END', label: '办结' },
        { code: 'TRANSFER', label: '转办' },
        { code: 'ADD_SIGN', label: '加签' }
      ]
    }
  } as InstanceDetailView
}

const fetchDetail = vi.mocked(fetchFlowInstanceDetail)
const flush = () => new Promise((resolve) => setTimeout(resolve, 0))
let unmount: () => void
afterEach(() => {
  unmount()
  vi.resetAllMocks()
})

function mount(drawer = false, taskId?: string, list = false) {
  const state = reactive({ instanceId: 'A', modelValue: true, taskId })
  const root = document.createElement('div')
  const app = createApp(() =>
    list ? h(FlowCenterListView) : drawer ? h(FlowInstanceDrawer, state) : h(FaFlowPanel, state)
  )
  const wrapper = defineComponent(
    (_, { slots }) =>
      () =>
        h('div', slots.default?.())
  )
  for (const name of ['Drawer', 'Descriptions', 'DescriptionsItem', 'Tag', 'Form', 'FormItem', 'Select']) {
    app.component(`El${name}`, wrapper)
  }
  if (list) {
    app.component('ElTable', wrapper)
    app.component(
      'ElTableColumn',
      defineComponent({
        props: ['label'],
        setup(props, { slots }) {
          return () =>
            props.label === '操作'
              ? h(
                  'div',
                  ['101', '102'].map((taskId) => slots.default?.({ row: { instanceId: 'A', taskId } }))
                )
              : null
        }
      })
    )
  }
  app.component('ElOption', wrapper)
  app.component(
    'ElButton',
    defineComponent(
      (_, { slots }) =>
        () =>
          h('button', slots.default?.())
    )
  )
  app.component(
    'ElDialog',
    defineComponent({
      props: ['modelValue'],
      render() {
        return this.modelValue ? h('dialog', [this.$slots.default?.(), this.$slots.footer?.()]) : null
      }
    })
  )
  app.component(
    'ElInput',
    defineComponent({
      props: ['modelValue'],
      emits: ['update:modelValue'],
      render() {
        return h('input', {
          value: this.modelValue,
          onInput: (event: Event) => this.$emit('update:modelValue', (event.target as HTMLInputElement).value)
        })
      }
    })
  )
  app.directive('loading', (element, binding) => {
    element.dataset.loading = String(binding.value)
  })
  app.mount(root)
  unmount = () => app.unmount()
  return { state, root }
}

it('clears drafts, dialogs and actions on a switch or a failed load', async () => {
  fetchDetail
    .mockResolvedValueOnce(detail('A'))
    .mockResolvedValueOnce(detail('B'))
    .mockRejectedValueOnce(new Error('C失败'))
  const { state, root } = mount()
  await flush()
  const input = root.querySelector('input')!
  input.value = '旧意见'
  input.dispatchEvent(new Event('input'))
  root.querySelectorAll('button')[1].click()
  await nextTick()
  expect(root.querySelector('dialog')).not.toBeNull()
  state.instanceId = 'B'
  await flush()
  expect(root.querySelector('input')?.value).toBe('')
  expect(root.querySelector('dialog')).toBeNull()
  state.instanceId = 'C'
  await flush()
  expect(root.querySelector('button')).toBeNull()
  expect(ElMessage.error).toHaveBeenCalledWith('C失败')
})

it('ignores stale drawer responses and refreshes on reopen', async () => {
  let resolveOld!: (result: InstanceDetailView) => void
  fetchDetail
    .mockReturnValueOnce(
      new Promise((resolve) => {
        resolveOld = resolve
      })
    )
    .mockResolvedValue(detail('B'))
  const { state, root } = mount(true)
  state.instanceId = 'B'
  await flush()
  resolveOld(detail('A'))
  await flush()
  expect(root.textContent).toContain('任务B')
  expect(fetchDetail).toHaveBeenCalledTimes(2)
  state.modelValue = false
  await nextTick()
  expect(root.querySelector('button')).toBeNull()
  state.modelValue = true
  await flush()
  expect(fetchDetail).toHaveBeenCalledTimes(3)
})

it('submits only the requested parallel task and never substitutes another one', async () => {
  fetchDetail.mockResolvedValueOnce(detail('A', '102')).mockResolvedValueOnce(detail('A', '101'))
  vi.mocked(executeFlowActionApi).mockResolvedValue(detail('A', '101'))
  const { state, root } = mount(false, '102')
  await flush()
  expect(fetchDetail).toHaveBeenCalledWith('A', '102')
  root.querySelector('button')!.click()
  await flush()
  expect(executeFlowActionApi).toHaveBeenCalledWith(expect.objectContaining({ taskId: '102' }))
  expect(root.querySelector('button')).toBeNull()
  state.taskId = '999'
  await flush()
  expect(root.querySelector('button')).toBeNull()
})

it('passes the clicked todo id through the drawer to the action', async () => {
  vi.mocked(fetchFlowTodoPage).mockResolvedValue({ records: [], total: 0 })
  fetchDetail.mockResolvedValue(detail('A', '102'))
  vi.mocked(executeFlowActionApi).mockResolvedValue(detail('A', '101'))
  const { root } = mount(false, undefined, true)
  await flush()
  root.querySelectorAll('button')[1].click()
  await flush()
  expect(fetchDetail).toHaveBeenCalledWith('A', '102')
  root.querySelector<HTMLButtonElement>('.action-bar button')!.click()
  await flush()
  expect(executeFlowActionApi).toHaveBeenCalledWith(expect.objectContaining({ taskId: '102' }))
  expect(root.querySelector('.action-bar')).toBeNull()
})

it('ignores a slow action result from a previous instance', async () => {
  let finish!: (result: InstanceDetailView) => void
  fetchDetail.mockResolvedValueOnce(detail('A')).mockResolvedValueOnce(detail('B'))
  vi.mocked(executeFlowActionApi).mockReturnValueOnce(
    new Promise((resolve) => {
      finish = resolve
    })
  )
  const { state, root } = mount()
  await flush()
  root.querySelector('button')!.click()
  await flush()
  state.instanceId = 'B'
  await flush()
  finish(detail('A'))
  await flush()
  expect(root.textContent).toContain('任务B')
  expect(ElMessage.success).not.toHaveBeenCalled()
})

it('invalidates pending confirmations when the instance changes', async () => {
  let confirm!: () => void
  confirmAction.mockReturnValue(
    new Promise((resolve) => {
      confirm = () => resolve()
    })
  )
  fetchDetail.mockResolvedValueOnce(detail('A')).mockResolvedValueOnce(detail('B'))
  const { state, root } = mount()
  await flush()
  root.querySelectorAll('button')[2].click()
  state.instanceId = 'B'
  await flush()
  confirm()
  await flush()
  expect(executeFlowActionApi).not.toHaveBeenCalled()
})

it.each(['TRANSFER', 'ADD_SIGN'])('submits %s as an array and rejects cleared picks', async (action) => {
  fetchDetail.mockResolvedValue(detail('A'))
  vi.mocked(executeFlowActionApi).mockResolvedValue(detail('A'))
  const { root } = mount()
  await flush()
  root.querySelectorAll<HTMLButtonElement>('.action-bar button')[action === 'TRANSFER' ? 3 : 4].click()
  await nextTick()
  const save = () => root.querySelector<HTMLButtonElement>('dialog > button:last-child')!.click()
  root.querySelector<HTMLButtonElement>('.pick')!.click()
  root.querySelector<HTMLButtonElement>('.clear')!.click()
  save()
  expect(executeFlowActionApi).not.toHaveBeenCalled()
  root.querySelector<HTMLButtonElement>('.pick')!.click()
  save()
  expect(executeFlowActionApi).toHaveBeenCalledWith(
    expect.objectContaining({ action, targetUserIds: action === 'TRANSFER' ? ['1'] : ['1', '2'] })
  )
  expect(previewNextNodeApi).not.toHaveBeenCalled()
})

const manual: PreviewNextResult = {
  selectMode: 'PRE_SELECT',
  nextNodeCode: 'review',
  nextNodeName: '复核',
  nextNodeKind: 'APPROVE',
  approveMode: 'OR',
  candidates: []
}

it('previews the exact task and requires selected approvers only for that transition', async () => {
  fetchDetail.mockResolvedValue(detail('A', '102'))
  vi.mocked(previewNextNodeApi).mockResolvedValueOnce(manual)
  vi.mocked(executeFlowActionApi).mockResolvedValue(detail('A', '102'))
  const { root } = mount(false, '102')
  await flush()
  root.querySelector('button')!.click()
  await flush()
  expect(previewNextNodeApi).toHaveBeenCalledWith(expect.objectContaining({ taskId: '102' }))
  expect(root.textContent).toContain('复核')
  const save = () => root.querySelector<HTMLButtonElement>('dialog > button:last-child')!.click()
  save()
  expect(executeFlowActionApi).not.toHaveBeenCalled()
  root.querySelector<HTMLButtonElement>('.pick')!.click()
  save()
  await flush()
  expect(executeFlowActionApi).toHaveBeenCalledWith(
    expect.objectContaining({ action: 'AGREE', taskId: '102', selectedNextAssignees: ['1', '2'] })
  )
  root.querySelector('button')!.click()
  await flush()
  expect(vi.mocked(executeFlowActionApi).mock.calls[1][0].selectedNextAssignees).toBeUndefined()
})

it('does not submit on a failed preview or reuse a late preview from another parallel task', async () => {
  let finish!: (preview: PreviewNextResult) => void
  vi.mocked(previewNextNodeApi)
    .mockReturnValueOnce(new Promise((resolve) => (finish = resolve)))
    .mockRejectedValueOnce(new Error('预演失败'))
  fetchDetail.mockResolvedValueOnce(detail('A', '101')).mockResolvedValueOnce(detail('A', '102'))
  const { root, state } = mount(false, '101')
  await flush()
  root.querySelector('button')!.click()
  state.taskId = '102'
  await flush()
  finish(manual)
  await flush()
  expect(root.querySelector('dialog')).toBeNull()
  root.querySelector('button')!.click()
  await flush()
  expect(ElMessage.error).toHaveBeenCalledWith('预演失败')
  expect(executeFlowActionApi).not.toHaveBeenCalled()
})
