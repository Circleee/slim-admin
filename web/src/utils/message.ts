import { isVNode, type App, type AppContext } from 'vue'
import {
  ElMessage,
  type MessageHandler,
  type MessageOptions,
  type MessageParams,
  type MessageParamsWithType,
  type MessageType
} from 'element-plus'

const MESSAGE_TYPES: readonly MessageType[] = ['primary', 'success', 'info', 'warning', 'error']

/** 并发请求同时失败时的极短聚合窗口（毫秒），窗口内只保留最后一次，避免 DOM 闪烁 */
const BURST_WINDOW_MS = 60

interface ActiveEntry {
  handler: MessageHandler
  type: MessageType
  text: string | null
}

interface PendingEntry {
  timer: ReturnType<typeof setTimeout>
  type: MessageType
  text: string | null
}

const rawMessage = ElMessage as unknown as (
  options?: MessageParams,
  appContext?: AppContext | null
) => MessageHandler
const rawCloseAll = ElMessage.closeAll.bind(ElMessage)

let installed = false
let activeError: ActiveEntry | null = null
const activeByText = new Map<string, ActiveEntry>()

let pendingError: PendingEntry | null = null
const pendingByText = new Map<string, PendingEntry>()

function normalizeOptions(
  params: MessageParams | MessageParamsWithType | undefined,
  explicitType?: MessageType
): MessageOptions {
  const base: MessageOptions =
    !params || typeof params === 'string' || isVNode(params) || typeof params === 'function'
      ? { message: params }
      : { ...params }

  return {
    ...base,
    type: explicitType || base.type || 'info'
  }
}

function extractText(message: MessageOptions['message']): string | null {
  if (typeof message === 'string') {
    return message.trim()
  }
  return null
}

function detachActive(entry: ActiveEntry) {
  if (activeError === entry) {
    activeError = null
  }
  if (entry.text && activeByText.get(entry.text) === entry) {
    activeByText.delete(entry.text)
  }
}

function closeActiveEntry(entry: ActiveEntry | null | undefined) {
  if (!entry) return
  detachActive(entry)
  entry.handler.close()
}

function cancelPendingError() {
  if (pendingError) {
    clearTimeout(pendingError.timer)
    pendingError = null
  }
}

function cancelPendingText(text: string) {
  const pending = pendingByText.get(text)
  if (pending) {
    clearTimeout(pending.timer)
    pendingByText.delete(text)
  }
}

function openNow(
  options: MessageOptions,
  type: MessageType,
  text: string | null,
  appContext?: AppContext | null
): ActiveEntry {
  // 错误提示：关闭之前仍在显示的错误提示，只保留最后一次
  if (type === 'error' && activeError) {
    closeActiveEntry(activeError)
  }

  // 相同内容提示：关闭之前相同内容的提示，只保留最后一次
  if (text && activeByText.has(text)) {
    closeActiveEntry(activeByText.get(text))
  }

  const userOnClose = options.onClose
  const entry: ActiveEntry = {
    handler: { close: () => undefined },
    type,
    text
  }

  entry.handler = rawMessage(
    {
      ...options,
      type,
      onClose: () => {
        detachActive(entry)
        userOnClose?.()
      }
    },
    appContext
  )

  if (type === 'error') {
    activeError = entry
  }
  if (text) {
    activeByText.set(text, entry)
  }

  return entry
}

/**
 * 统一消息提示入口：
 * 1. 忽略空字符串提示（例如 401 已由拦截器统一处理后的静默错误）
 * 2. 错误类提示（error）全局只保留最后一次
 * 3. 相同文案提示全局只保留最后一次，避免并发请求或重复点击造成弹窗堆叠
 */
export function showMessage(
  params?: MessageParams,
  appContext?: AppContext | null,
  explicitType?: MessageType
): MessageHandler {
  const options = normalizeOptions(params, explicitType)
  const type: MessageType = options.type || 'info'
  const text = extractText(options.message)

  // 忽略纯空白字符串消息
  if (typeof options.message === 'string' && !text) {
    return { close: () => undefined }
  }

  let openedEntry: ActiveEntry | null = null
  let cancelled = false

  if (type === 'error') {
    cancelPendingError()
    if (text) {
      cancelPendingText(text)
    }

    const timer = setTimeout(() => {
      pendingError = null
      if (!cancelled) {
        openedEntry = openNow(options, type, text, appContext)
      }
    }, BURST_WINDOW_MS)

    pendingError = { timer, type, text }

    return {
      close: () => {
        cancelled = true
        if (pendingError?.timer === timer) {
          cancelPendingError()
        }
        if (openedEntry) {
          closeActiveEntry(openedEntry)
          openedEntry = null
        }
      }
    }
  }

  if (text) {
    cancelPendingText(text)
    if (pendingError?.text === text) {
      cancelPendingError()
    }

    const timer = setTimeout(() => {
      pendingByText.delete(text)
      if (!cancelled) {
        openedEntry = openNow(options, type, text, appContext)
      }
    }, BURST_WINDOW_MS)

    pendingByText.set(text, { timer, type, text })

    return {
      close: () => {
        cancelled = true
        if (pendingByText.get(text)?.timer === timer) {
          cancelPendingText(text)
        }
        if (openedEntry) {
          closeActiveEntry(openedEntry)
          openedEntry = null
        }
      }
    }
  }

  // 非字符串（如 VNode）直接展示
  openedEntry = openNow(options, type, null, appContext)
  return {
    close: () => {
      if (openedEntry) {
        closeActiveEntry(openedEntry)
        openedEntry = null
      }
    }
  }
}

function closeAllManaged(type?: MessageType) {
  if (!type || type === 'error') {
    cancelPendingError()
    activeError = null
  }
  for (const [text, pending] of pendingByText.entries()) {
    if (!type || pending.type === type) {
      clearTimeout(pending.timer)
      pendingByText.delete(text)
    }
  }
  for (const [text, entry] of activeByText.entries()) {
    if (!type || entry.type === type) {
      activeByText.delete(text)
    }
  }
  rawCloseAll(type)
}

/**
 * 安装全局 ElMessage 统一去重/只弹最后一次拦截器
 */
export function setupGlobalMessage(app?: App) {
  if (!installed) {
    installed = true

    for (const type of MESSAGE_TYPES) {
      ElMessage[type] = (params?: MessageParamsWithType, appContext?: AppContext | null) =>
        showMessage(params, appContext, type)
    }
    ElMessage.closeAll = closeAllManaged
  }

  if (app) {
    const unified = ((params?: MessageParams, appContext?: AppContext | null) =>
      showMessage(params, appContext)) as typeof ElMessage
    for (const type of MESSAGE_TYPES) {
      unified[type] = ElMessage[type]
    }
    unified.closeAll = closeAllManaged
    unified.closeAllByPlacement = ElMessage.closeAllByPlacement
    app.config.globalProperties.$message = unified
  }
}
