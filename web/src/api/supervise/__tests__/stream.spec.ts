import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { TOKEN_KEY } from '@/api/http'
import { closeSuperviseStream, subscribeSuperviseStream } from '../stream'

class MockEventSource {
  static instances: MockEventSource[] = []
  url: string
  closed = false
  onerror: ((ev: Event) => void) | null = null
  private listeners = new Map<string, Array<(ev: MessageEvent) => void>>()

  constructor(url: string) {
    this.url = url
    MockEventSource.instances.push(this)
  }

  addEventListener(type: string, cb: (ev: MessageEvent) => void) {
    const list = this.listeners.get(type) || []
    list.push(cb)
    this.listeners.set(type, list)
  }

  close() {
    this.closed = true
  }
}

describe('supervise SSE stream', () => {
  beforeEach(() => {
    vi.useFakeTimers()
    MockEventSource.instances = []
    localStorage.setItem(TOKEN_KEY, 'test-token')
    vi.stubGlobal('EventSource', MockEventSource)
  })

  afterEach(() => {
    closeSuperviseStream()
    localStorage.clear()
    vi.unstubAllGlobals()
    vi.useRealTimers()
  })

  it('短时间切换页面重新订阅时复用同一连接，超过宽限期后再关闭', () => {
    const unsub1 = subscribeSuperviseStream({})
    expect(MockEventSource.instances).toHaveLength(1)
    const first = MockEventSource.instances[0]

    // 离开旧页面后，在 1500ms 宽限期内进入另一监督页面应无缝复用
    unsub1()
    vi.advanceTimersByTime(500)
    expect(first.closed).toBe(false)

    const unsub2 = subscribeSuperviseStream({})
    expect(MockEventSource.instances).toHaveLength(1)
    expect(first.closed).toBe(false)

    // 全部取消订阅并超过 1500ms 后自动释放连接
    unsub2()
    vi.advanceTimersByTime(1500)
    expect(first.closed).toBe(true)
  })

  it('主动调用 closeSuperviseStream 时立即关闭连接不等待宽限期', () => {
    const unsub = subscribeSuperviseStream({})
    const first = MockEventSource.instances[0]
    unsub()
    expect(first.closed).toBe(false)

    closeSuperviseStream()
    expect(first.closed).toBe(true)
  })
})
