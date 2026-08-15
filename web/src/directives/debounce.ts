import type { Directive, DirectiveBinding } from 'vue'

export interface DebounceOptions {
  fn: (event: Event) => void
  event?: string
  delay?: number
  immediate?: boolean
}

export type DebounceValue = ((event: Event) => void) | DebounceOptions

interface DebounceState {
  eventName: string
  binding: DirectiveBinding<DebounceValue>
  timer: number | null
  handler: (event: Event) => void
}

const stateMap = new WeakMap<HTMLElement, DebounceState>()

function parseConfig(binding: DirectiveBinding<DebounceValue>) {
  const val = binding.value
  const arg = binding.arg
  const argDelay = arg && /^\d+$/.test(arg) ? Number(arg) : undefined
  const argEvent = arg && !/^\d+$/.test(arg) ? arg : undefined
  if (typeof val === 'function') {
    return {
      fn: val,
      eventName: argEvent || 'click',
      delay: argDelay ?? 300,
      immediate: Boolean(binding.modifiers.immediate)
    }
  }
  return {
    fn: val?.fn,
    eventName: val?.event || argEvent || 'click',
    delay: val?.delay ?? argDelay ?? 300,
    immediate: val?.immediate ?? Boolean(binding.modifiers.immediate)
  }
}

function bind(el: HTMLElement, binding: DirectiveBinding<DebounceValue>) {
  const initial = parseConfig(binding)
  const state: DebounceState = {
    eventName: initial.eventName,
    binding,
    timer: null,
    handler: (event: Event) => {
      const cfg = parseConfig(state.binding)
      if (typeof cfg.fn !== 'function') return
      if (cfg.immediate) {
        const callNow = state.timer === null
        if (state.timer !== null) window.clearTimeout(state.timer)
        state.timer = window.setTimeout(() => {
          state.timer = null
        }, cfg.delay)
        if (callNow) cfg.fn(event)
      } else {
        if (state.timer !== null) window.clearTimeout(state.timer)
        state.timer = window.setTimeout(() => {
          state.timer = null
          cfg.fn(event)
        }, cfg.delay)
      }
    }
  }
  el.addEventListener(state.eventName, state.handler)
  stateMap.set(el, state)
}

/**
 * 防抖指令：v-debounce="fn" | v-debounce:500="fn" | v-debounce:input="fn" | v-debounce.immediate="fn"
 */
export const debounceDirective: Directive<HTMLElement, DebounceValue> = {
  mounted(el, binding) {
    bind(el, binding)
  },
  updated(el, binding) {
    const state = stateMap.get(el)
    if (!state) return bind(el, binding)
    const nextEvent = parseConfig(binding).eventName
    if (nextEvent !== state.eventName) {
      el.removeEventListener(state.eventName, state.handler)
      state.eventName = nextEvent
      el.addEventListener(nextEvent, state.handler)
    }
    state.binding = binding
  },
  unmounted(el) {
    const state = stateMap.get(el)
    if (state) {
      if (state.timer !== null) window.clearTimeout(state.timer)
      el.removeEventListener(state.eventName, state.handler)
      stateMap.delete(el)
    }
  }
}
