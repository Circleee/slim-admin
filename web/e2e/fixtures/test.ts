import { test as base, expect, type ConsoleMessage, type Page, type Response } from '@playwright/test'

export const E2E_USERS = {
  admin: { username: 'admin', password: '1' },
  user: { username: 'admin_sz', password: '1' }
} as const

export interface RecordedRuntimeError {
  kind: 'pageerror' | 'console.error' | 'http' | 'api-code'
  url?: string
  status?: number
  code?: number
  message: string
}

export interface ExpectedErrorRule {
  urlPattern?: RegExp | string
  statuses?: number[]
  codes?: number[]
  allowConsoleResourceError?: boolean
  consolePatterns?: RegExp[]
}

export interface RuntimeGuard {
  allowExpected: <T>(rule: ExpectedErrorRule, fn: () => Promise<T>) => Promise<T>
  getRecordedErrors: () => RecordedRuntimeError[]
  getAllowedErrors: () => RecordedRuntimeError[]
  flushPendingChecks: () => Promise<void>
  assertNoErrors: () => Promise<void>
}

function matchesUrl(url: string | undefined, pattern: RegExp | string | undefined): boolean {
  if (!pattern) return true
  if (!url) return false
  return typeof pattern === 'string' ? url.includes(pattern) : pattern.test(url)
}

function shouldSuppressError(err: RecordedRuntimeError, rules: ExpectedErrorRule[]): boolean {
  for (const rule of rules) {
    if (err.kind === 'pageerror') continue
    if (err.kind === 'console.error') {
      if (
        rule.allowConsoleResourceError &&
        /Failed to load resource: the server responded with a status of \d+/i.test(err.message)
      ) {
        return true
      }
      if (rule.consolePatterns?.some((re) => re.test(err.message))) {
        return true
      }
      continue
    }
    if (err.kind === 'http') {
      const urlOk = matchesUrl(err.url, rule.urlPattern)
      const statusOk = !rule.statuses || (err.status !== undefined && rule.statuses.includes(err.status))
      if (urlOk && statusOk) return true
    }
    if (err.kind === 'api-code') {
      const urlOk = matchesUrl(err.url, rule.urlPattern)
      const codeOk = !rule.codes || (err.code !== undefined && rule.codes.includes(err.code))
      if (urlOk && codeOk) return true
    }
  }
  return false
}

export function e2eId(prefix: string): string {
  const ts = Date.now().toString().slice(-6)
  const rand = Math.floor(Math.random() * 1000)
    .toString()
    .padStart(3, '0')
  return `e2e_${prefix}_${ts}_${rand}`
}

export const test = base.extend<{ guard: RuntimeGuard }>({
  guard: [
    async ({ context }, use, testInfo) => {
      const unexpectedErrors: RecordedRuntimeError[] = []
      const allowedErrors: RecordedRuntimeError[] = []
      const activeRules: ExpectedErrorRule[] = []
      const pendingChecks = new Set<Promise<void>>()
      const attachedPages = new WeakSet<Page>()

      const record = (err: RecordedRuntimeError) => {
        if (shouldSuppressError(err, activeRules)) {
          allowedErrors.push(err)
        } else {
          unexpectedErrors.push(err)
        }
      }

      const attachPage = (targetPage: Page) => {
        if (attachedPages.has(targetPage)) return
        attachedPages.add(targetPage)

        targetPage.on('pageerror', (error: Error) => {
          record({
            kind: 'pageerror',
            url: targetPage.url(),
            message: error.stack || error.message || String(error)
          })
        })

        targetPage.on('console', (msg: ConsoleMessage) => {
          if (msg.type() === 'error') {
            record({
              kind: 'console.error',
              url: targetPage.url(),
              message: msg.text()
            })
          }
        })

        targetPage.on('response', (res: Response) => {
          const task = (async () => {
            const url = res.url()
            const status = res.status()
            const headers = res.headers()
            const contentType = (headers['content-type'] || '').toLowerCase()

            if (status >= 400) {
              record({
                kind: 'http',
                url,
                status,
                message: `HTTP ${status} on ${res.request().method()} ${url}`
              })
              return
            }

            // 跳过流式响应、静态资源或空响应，仅校验后端 JSON 包装体 code !== 200
            if (!url.includes('/api/') || !contentType.includes('application/json') || status === 204) {
              return
            }

            try {
              const body = (await res.json()) as { code?: unknown; message?: unknown } | null
              if (body && typeof body.code === 'number' && body.code !== 200) {
                record({
                  kind: 'api-code',
                  url,
                  status,
                  code: body.code,
                  message: `API code=${body.code} (${String(body.message || '无错误描述')}) on ${res.request().method()} ${url}`
                })
              }
            } catch {
              // 页面关闭或流中止时忽略 JSON 读取异常
            }
          })()
          pendingChecks.add(task)
          void task.finally(() => pendingChecks.delete(task))
        })
      }

      for (const p of context.pages()) {
        attachPage(p)
      }
      context.on('page', attachPage)

      const flushPendingChecks = async () => {
        await Promise.allSettled(Array.from(pendingChecks))
      }

      const assertNoErrors = async () => {
        await flushPendingChecks()
        if (unexpectedErrors.length > 0) {
          const summary = unexpectedErrors.map((e, idx) => `${idx + 1}. [${e.kind}] ${e.message}`).join('\n')
          throw new Error(
            `全局红线校验失败（${testInfo.title}），检测到 ${unexpectedErrors.length} 个未预期异常:\n${summary}`
          )
        }
      }

      const guard: RuntimeGuard = {
        async allowExpected(rule, fn) {
          await flushPendingChecks()
          activeRules.push(rule)
          try {
            const result = await fn()
            // 留出微小窗口等待浏览器派发异步 console.error / response 事件
            await new Promise((r) => setTimeout(r, 250))
            await flushPendingChecks()
            return result
          } finally {
            const idx = activeRules.lastIndexOf(rule)
            if (idx >= 0) activeRules.splice(idx, 1)
          }
        },
        getRecordedErrors: () => [...unexpectedErrors],
        getAllowedErrors: () => [...allowedErrors],
        flushPendingChecks,
        assertNoErrors
      }

      await use(guard)
      await assertNoErrors()
    },
    { auto: true }
  ]
})

export { expect }
