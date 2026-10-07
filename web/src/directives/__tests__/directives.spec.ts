import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { DirectiveBinding, ObjectDirective } from 'vue'
import { copyDirective, type CopyValue } from '../copy'
import { debounceDirective, type DebounceValue } from '../debounce'
import { throttleDirective, type ThrottleValue } from '../throttle'

const debounceObj = debounceDirective as ObjectDirective<HTMLElement, DebounceValue>
const throttleObj = throttleDirective as ObjectDirective<HTMLElement, ThrottleValue>
const copyObj = copyDirective as ObjectDirective<HTMLElement, CopyValue>

vi.mock('element-plus', () => ({
  ElMessage: {
    success: vi.fn(),
    warning: vi.fn(),
    error: vi.fn()
  }
}))

function makeBinding<T>(
  value: T,
  extra?: Partial<Pick<DirectiveBinding<T>, 'arg' | 'modifiers'>>
): DirectiveBinding<T> {
  return {
    value,
    oldValue: null,
    arg: extra?.arg,
    modifiers: extra?.modifiers || {},
    instance: null,
    dir: {}
  }
}

describe('custom directives', () => {
  beforeEach(() => {
    vi.useFakeTimers()
  })

  afterEach(() => {
    vi.useRealTimers()
  })

  it('v-debounce collapses rapid clicks and cleans up on unmount', () => {
    const el = document.createElement('button')
    const spy = vi.fn()
    const binding = makeBinding<DebounceValue>(spy, { arg: '200' })

    debounceObj.mounted?.(el, binding, null as never, null as never)
    el.click()
    vi.advanceTimersByTime(100)
    el.click()
    vi.advanceTimersByTime(199)
    expect(spy).not.toHaveBeenCalled()

    vi.advanceTimersByTime(1)
    expect(spy).toHaveBeenCalledTimes(1)

    el.click()
    debounceObj.unmounted?.(el, binding, null as never, null as never)
    vi.advanceTimersByTime(500)
    expect(spy).toHaveBeenCalledTimes(1)
  })

  it('v-debounce.immediate invokes leading edge once per window', () => {
    const el = document.createElement('button')
    const spy = vi.fn()
    const binding = makeBinding<DebounceValue>(spy, {
      arg: '300',
      modifiers: { immediate: true }
    })

    debounceObj.mounted?.(el, binding, null as never, null as never)
    el.click()
    el.click()
    expect(spy).toHaveBeenCalledTimes(1)

    vi.advanceTimersByTime(300)
    el.click()
    expect(spy).toHaveBeenCalledTimes(2)
    debounceObj.unmounted?.(el, binding, null as never, null as never)
  })

  it('v-throttle limits repeated invocations within delay window', () => {
    const el = document.createElement('button')
    const spy = vi.fn()
    const binding = makeBinding<ThrottleValue>(spy, { arg: '500' })

    throttleObj.mounted?.(el, binding, null as never, null as never)
    el.click()
    vi.advanceTimersByTime(200)
    el.click()
    expect(spy).toHaveBeenCalledTimes(1)

    vi.advanceTimersByTime(350)
    el.click()
    expect(spy).toHaveBeenCalledTimes(2)
    throttleObj.unmounted?.(el, binding, null as never, null as never)
  })

  it('v-copy writes payload via clipboard API on configured event', async () => {
    const writeText = vi.fn().mockResolvedValue(undefined)
    Object.defineProperty(navigator, 'clipboard', {
      value: { writeText },
      configurable: true
    })

    const el = document.createElement('span')
    const binding = makeBinding<CopyValue>('POST_CODE_001', {
      modifiers: { dblclick: true, silent: true }
    })

    copyObj.mounted?.(el, binding, null as never, null as never)
    el.dispatchEvent(new MouseEvent('click'))
    expect(writeText).not.toHaveBeenCalled()

    el.dispatchEvent(new MouseEvent('dblclick'))
    await Promise.resolve()
    expect(writeText).toHaveBeenCalledWith('POST_CODE_001')
    copyObj.unmounted?.(el, binding, null as never, null as never)
  })
})
