import { reactive } from 'vue'

export const routeProgressState = reactive({
  visible: false,
  failed: false,
  percent: 0
})

let showDelayTimer: number | null = null
let trickleTimer: number | null = null
let hideTimer: number | null = null

function clearTimers() {
  if (showDelayTimer !== null) {
    window.clearTimeout(showDelayTimer)
    showDelayTimer = null
  }
  if (trickleTimer !== null) {
    window.clearInterval(trickleTimer)
    trickleTimer = null
  }
  if (hideTimer !== null) {
    window.clearTimeout(hideTimer)
    hideTimer = null
  }
}

/** 启动路由切换进度条（80ms 延迟显现，本地缓存秒开时不闪烁） */
export function startRouteProgress() {
  clearTimers()
  routeProgressState.failed = false
  showDelayTimer = window.setTimeout(() => {
    showDelayTimer = null
    routeProgressState.visible = true
    routeProgressState.percent = 14
    trickleTimer = window.setInterval(() => {
      if (routeProgressState.percent >= 86) return
      const step = Math.max(1.5, (88 - routeProgressState.percent) * 0.14)
      routeProgressState.percent = Math.min(86, routeProgressState.percent + step)
    }, 180)
  }, 80)
}

export function finishRouteProgress() {
  clearTimers()
  if (!routeProgressState.visible) {
    routeProgressState.percent = 0
    return
  }
  routeProgressState.percent = 100
  hideTimer = window.setTimeout(() => {
    routeProgressState.visible = false
    routeProgressState.percent = 0
    routeProgressState.failed = false
    hideTimer = null
  }, 220)
}

export function failRouteProgress() {
  clearTimers()
  routeProgressState.failed = true
  routeProgressState.visible = true
  routeProgressState.percent = 100
  hideTimer = window.setTimeout(() => {
    routeProgressState.visible = false
    routeProgressState.percent = 0
    routeProgressState.failed = false
    hideTimer = null
  }, 420)
}
