import { onActivated, onBeforeUnmount, onDeactivated, onMounted, ref } from 'vue'
import {
  subscribeSuperviseStream,
  type SseAlertPayload,
  type SseAlertResolvedPayload,
  type SseCdcEventPayload
} from '@/api/supervise/stream'

export interface UseSuperviseStreamOptions {
  /** 是否在挂载/激活时自动订阅，默认 true */
  autoConnect?: boolean
  onOpen?: () => void
  onError?: () => void
  onCdcEvent?: (evt: SseCdcEventPayload) => void
  onAlert?: (alert: SseAlertPayload) => void
  onAlertResolved?: (resolved: SseAlertResolvedPayload) => void
}

/**
 * 封装数据监督 SSE 订阅生命周期（自动适配 KeepAlive activated/deactivated 与组件卸载清理）
 */
export function useSuperviseStream(options: UseSuperviseStreamOptions = {}) {
  const connected = ref(false)
  let unsubscribe: (() => void) | null = null

  function start() {
    if (unsubscribe) return
    unsubscribe = subscribeSuperviseStream({
      onOpen: () => {
        connected.value = true
        options.onOpen?.()
      },
      onError: () => {
        connected.value = false
        options.onError?.()
      },
      onCdcEvent: options.onCdcEvent,
      onAlert: options.onAlert,
      onAlertResolved: options.onAlertResolved
    })
  }

  function stop() {
    unsubscribe?.()
    unsubscribe = null
    connected.value = false
  }

  if (options.autoConnect !== false) {
    onMounted(start)
    onActivated(start)
  }
  onDeactivated(stop)
  onBeforeUnmount(stop)

  return {
    connected,
    start,
    stop
  }
}
