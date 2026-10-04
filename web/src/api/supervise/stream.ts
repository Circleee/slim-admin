import { TOKEN_KEY } from '../http'

export interface SseAlertPayload {
  id: string
  ruleName: string
  severity: string
  severityName?: string
  colorHex?: string
  tableName: string
  opType: string
  pkValue: string
  title: string
  summary: string
  createTime: string
}

export interface SseCdcEventPayload {
  id: string
  sourceId: string
  sourceCode: string
  tableName: string
  captureMode: string
  opType: string
  pkValue: string
  changedFields: string[]
  matchedRuleCount: number
  eventTime: string
}

export interface SseAlertResolvedPayload {
  ruleId: string
  ruleName: string
  severity: string
  severityName?: string
  pkValue: string
  resolvedCount: number
  reason: string
  resolveTime: string
}

export interface SuperviseStreamHandlers {
  onOpen?: () => void
  onError?: () => void
  onCdcEvent?: (evt: SseCdcEventPayload) => void
  onAlert?: (alert: SseAlertPayload) => void
  onAlertResolved?: (resolved: SseAlertResolvedPayload) => void
}

const streamSubscribers = new Set<SuperviseStreamHandlers>()
let sharedEventSource: EventSource | null = null
let sharedEventSourceToken = ''
let sharedStreamOpen = false

/**
 * 主动关闭当前标签页共享的 SSE 连接（如退出登录时调用）
 */
export function closeSuperviseStream(): void {
  if (sharedEventSource) {
    sharedEventSource.close()
    sharedEventSource = null
  }
  sharedEventSourceToken = ''
  sharedStreamOpen = false
}

function ensureSharedSuperviseStream(): void {
  const token = localStorage.getItem(TOKEN_KEY) || ''
  if (!token) {
    closeSuperviseStream()
    return
  }
  if (sharedEventSource && sharedEventSourceToken === token) {
    return
  }
  closeSuperviseStream()
  const base = import.meta.env.VITE_API_BASE_URL || '/api'
  const url = `${base}/sup/stream?${TOKEN_KEY}=${encodeURIComponent(token)}`
  const es = new EventSource(url)
  sharedEventSource = es
  sharedEventSourceToken = token

  es.addEventListener('connected', () => {
    sharedStreamOpen = true
    streamSubscribers.forEach((h) => h.onOpen?.())
  })
  es.addEventListener('cdc_event', (ev: MessageEvent) => {
    try {
      const payload = JSON.parse(ev.data) as SseCdcEventPayload
      streamSubscribers.forEach((h) => h.onCdcEvent?.(payload))
    } catch {
      // ignore
    }
  })
  es.addEventListener('sup_alert', (ev: MessageEvent) => {
    try {
      const payload = JSON.parse(ev.data) as SseAlertPayload
      streamSubscribers.forEach((h) => h.onAlert?.(payload))
    } catch {
      // ignore
    }
  })
  es.addEventListener('sup_alert_resolved', (ev: MessageEvent) => {
    try {
      const payload = JSON.parse(ev.data) as SseAlertResolvedPayload
      streamSubscribers.forEach((h) => h.onAlertResolved?.(payload))
    } catch {
      // ignore
    }
  })
  es.onerror = () => {
    sharedStreamOpen = false
    streamSubscribers.forEach((h) => h.onError?.())
  }
}

/**
 * 订阅数据监督 SSE 实时事件流（全局单连接复用 + 引用计数，避免多页面缓存耗尽 HTTP/1.1 连接池）
 */
export function subscribeSuperviseStream(handlers: SuperviseStreamHandlers): () => void {
  streamSubscribers.add(handlers)
  ensureSharedSuperviseStream()
  if (sharedStreamOpen) {
    handlers.onOpen?.()
  }

  return () => {
    streamSubscribers.delete(handlers)
    if (streamSubscribers.size === 0) {
      closeSuperviseStream()
    }
  }
}
