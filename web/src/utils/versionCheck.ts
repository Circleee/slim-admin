import { h } from 'vue'
import { ElButton, ElMessage, ElNotification } from 'element-plus'

const MIN_CHECK_INTERVAL_MS = 60_000
const CHUNK_RELOAD_KEY = 'slim-admin-chunk-reload-at'
const CHUNK_RELOAD_COOLDOWN_MS = 15_000

let lastCheckAt = 0
let updateNotified = false
let checkerInitialized = false

function isChunkLoadFailure(err: unknown): boolean {
  const msg = err instanceof Error ? err.message : String(err || '')
  return (
    /Failed to fetch dynamically imported module/i.test(msg) ||
    /Importing a module script failed/i.test(msg) ||
    /Loading chunk [\w-]+ failed/i.test(msg) ||
    /Unable to preload CSS/i.test(msg)
  )
}

function reloadOnceSafely(reasonText: string): boolean {
  try {
    const now = Date.now()
    const prev = Number(sessionStorage.getItem(CHUNK_RELOAD_KEY) || '0')
    if (now - prev < CHUNK_RELOAD_COOLDOWN_MS) {
      return false
    }
    sessionStorage.setItem(CHUNK_RELOAD_KEY, String(now))
  } catch {
    // ignore storage errors
  }
  ElMessage.info(reasonText)
  window.setTimeout(() => {
    window.location.reload()
  }, 350)
  return true
}

function notifyNewVersion() {
  if (updateNotified) return
  updateNotified = true
  ElNotification({
    title: '系统已更新',
    type: 'info',
    position: 'bottom-right',
    duration: 0,
    message: h('div', { style: 'display:flex;flex-direction:column;gap:10px;line-height:1.55' }, [
      h('span', '检测到前端已发布新版本，建议刷新页面以获取最新功能并避免旧模块加载失败。'),
      h('div', { style: 'display:flex;justify-content:flex-end' }, [
        h(
          ElButton,
          {
            type: 'primary',
            size: 'small',
            onClick: () => window.location.reload()
          },
          () => '立即刷新'
        )
      ])
    ])
  })
}

/** 对比线上 ./version.json 与当前构建版本号，发现发版则弹出右下角刷新提示 */
export async function checkAppVersion(force = false): Promise<void> {
  if (!import.meta.env.PROD || updateNotified) return
  const now = Date.now()
  if (!force && now - lastCheckAt < MIN_CHECK_INTERVAL_MS) return
  lastCheckAt = now

  try {
    const res = await fetch(`./version.json?t=${now}`, { cache: 'no-store' })
    if (!res.ok) return
    const data = (await res.json()) as { version?: string }
    if (data?.version && typeof __APP_BUILD_TIME__ === 'string' && data.version !== __APP_BUILD_TIME__) {
      notifyNewVersion()
    }
  } catch {
    // 弱网或离线时静默跳过
  }
}

/** 路由懒加载或 Vite 预加载失败时自动安全刷新一次（15s 冷却防死循环） */
export function handleDynamicImportError(err: unknown): boolean {
  if (!isChunkLoadFailure(err)) return false
  return reloadOnceSafely('检测到系统已发布新版本，正在为您自动刷新页面...')
}

/** 注册发版检测监听器（仅生产构建生效：切回标签页 / 网络恢复 / Vite preloadError） */
export function setupVersionChecker() {
  if (!import.meta.env.PROD || checkerInitialized) return
  checkerInitialized = true

  document.addEventListener('visibilitychange', () => {
    if (document.visibilityState === 'visible') {
      void checkAppVersion()
    }
  })

  window.addEventListener('online', () => {
    void checkAppVersion()
  })

  window.addEventListener('vite:preloadError', (event) => {
    event.preventDefault()
    reloadOnceSafely('检测到静态资源已更新，正在为您自动刷新页面...')
  })
}
