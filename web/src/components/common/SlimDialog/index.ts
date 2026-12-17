import { markRaw, ref, type Component } from 'vue'

export interface DialogContentExposed {
  submit?: () => unknown | Promise<unknown>
  [key: string]: unknown
}

export interface SlimDialogOptions<T = unknown> {
  /** 弹窗标题 */
  title: string
  /** 弹窗主体渲染的 Vue 组件 */
  component: Component
  /** 透传给内容组件的 props */
  props?: Record<string, unknown>
  /** 弹窗宽度，默认 520px */
  width?: string | number
  /** 顶部偏移距离 */
  top?: string
  /** 是否允许拖拽 */
  draggable?: boolean
  /** 点击遮罩是否关闭，默认 false 防误触丢表单 */
  closeOnClickModal?: boolean
  /** 按 Esc 是否关闭，默认 true */
  closeOnPressEscape?: boolean
  /** 是否显示右上角关闭按钮，默认 true */
  showClose?: boolean
  /** 是否隐藏默认底部按钮区（纯展示或子组件自管底部时可设为 true） */
  hideFooter?: boolean
  /** 确认按钮文案，默认「确定」 */
  confirmText?: string
  /** 取消按钮文案，默认「取消」 */
  cancelText?: string
  /** 确认按钮主题类型 */
  confirmType?: 'primary' | 'success' | 'warning' | 'danger' | 'info'
  /**
   * 点击确定回调（自动管理按钮 loading）：
   * - 可显式调用 close(result) 关闭并回传结果；
   * - 若未显式调用 close 且返回值不为 false，则在 resolve 后自动关闭；
   * - 返回 false 或抛出异常时保持弹窗打开。
   */
  onConfirm?: (
    instance: DialogContentExposed | null,
    close: (result?: T) => void
  ) => unknown | Promise<unknown>
  /** 取消或关闭前回调 */
  onCancel?: () => void
  /** 退场动画彻底结束后的回调 */
  onClosed?: (result?: T) => void
}

export interface SlimDialogHandle<T = unknown> {
  id: number
  close: (result?: T) => void
  updateTitle: (title: string) => void
  promise: Promise<T | undefined>
}

export interface InternalDialogEntry {
  id: number
  visible: boolean
  confirmLoading: boolean
  settled: boolean
  result: unknown
  options: SlimDialogOptions<unknown>
  resolvePromise: (value: unknown) => void
}

let dialogSeq = 1
export const dialogStack = ref<InternalDialogEntry[]>([])

export function closeDialog(id: number, result?: unknown): void {
  const entry = dialogStack.value.find((d) => d.id === id)
  if (!entry) return
  if (!entry.settled) {
    entry.settled = true
    entry.result = result
    entry.resolvePromise(result)
  }
  entry.visible = false
}

export function removeDialogEntry(id: number): void {
  const idx = dialogStack.value.findIndex((d) => d.id === id)
  if (idx === -1) return
  const [entry] = dialogStack.value.splice(idx, 1)
  if (!entry.settled) {
    entry.settled = true
    entry.options.onCancel?.()
    entry.resolvePromise(undefined)
  }
  entry.options.onClosed?.(entry.result)
}

export function closeAllDialogs(): void {
  for (const entry of dialogStack.value) {
    if (!entry.settled) {
      entry.settled = true
      entry.options.onCancel?.()
      entry.resolvePromise(undefined)
    }
    entry.visible = false
  }
}

/**
 * 函数式弹窗入口：一行调用弹出任意 Vue 组件，自动继承 Pinia / Router / I18n / 指令与全局主题
 */
export function openDialog<T = unknown>(options: SlimDialogOptions<T>): SlimDialogHandle<T> {
  const id = ++dialogSeq
  let resolvePromise!: (value: T | undefined) => void
  const promise = new Promise<T | undefined>((resolve) => {
    resolvePromise = resolve
  })

  const normalized: SlimDialogOptions<unknown> = {
    width: '520px',
    closeOnClickModal: false,
    closeOnPressEscape: true,
    showClose: true,
    hideFooter: false,
    confirmText: '确定',
    cancelText: '取消',
    confirmType: 'primary',
    ...(options as SlimDialogOptions<unknown>),
    component: markRaw(options.component)
  }

  dialogStack.value.push({
    id,
    visible: true,
    confirmLoading: false,
    settled: false,
    result: undefined,
    options: normalized,
    resolvePromise: resolvePromise as (value: unknown) => void
  })

  return {
    id,
    close: (result?: T) => closeDialog(id, result),
    updateTitle: (title: string) => {
      const target = dialogStack.value.find((d) => d.id === id)
      if (target) target.options.title = title
    },
    promise
  }
}

/**
 * Promise 风格函数式弹窗快捷封装（await 获取关闭结果）
 */
export function openDialogAsync<T = unknown>(options: SlimDialogOptions<T>): Promise<T | undefined> {
  return openDialog<T>(options).promise
}
