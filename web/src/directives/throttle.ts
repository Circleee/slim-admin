import type { Directive, DirectiveBinding } from 'vue'

export interface ThrottleOptions {
  fn: (event: Event) => void
  event?: string
  delay?: number
}

export type ThrottleValue = ((event: Event) => void) | ThrottleOptions

interface ThrottleState {
  eventName: string
  binding: DirectiveBinding<ThrottleValue>
  lastRun: number
  handler: (event: Event) => void
}

const stateMap = new WeakMap<HTMLElement, ThrottleState>()

function parseConfig(binding: DirectiveBinding<ThrottleValue>) {
  const val = binding.value
  const arg = binding.arg
  const argDelay = arg && /^\d+$/.test(arg) ? Number(arg) : undefined
  const argEvent = arg && !/^\d+$/.test(arg) ? arg : undefined
  if (typeof val === 'function') {
    return {
      fn: val,
      eventName: argEvent || 'click',
      delay: argDelay ?? 800
    }
  }
  return {
    fn: val?.fn,
    eventName: val?.event || argEvent || 'click',
    delay: val?.delay ?? argDelay ?? 800
  }
}

function bind(el: HTMLElement, binding: DirectiveBinding<ThrottleValue>) {
  const initial = parseConfig(binding)
  const state: ThrottleState = {
    eventName: initial.eventName,
    binding,
    lastRun: 0,
    handler: (event: Event) => {
      const cfg = parseConfig(state.binding)
      if (typeof cfg.fn !== 'function') return
      const now = Date.now()
      if (now - state.lastRun >= cfg.delay) {
        state.lastRun = now
        cfg.fn(event)
      }
    }
  }
  el.addEventListener(state.eventName, state.handler)
  stateMap.set(el, state)
}

/**
 * 节流指令：v-throttle="fn" | v-throttle:1500="fn" | v-throttle="{ fn, event, delay }"
 */
export const throttleDirective: Directive<HTMLElement, ThrottleValue> = {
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
      el.removeEventListener(state.eventName, state.handler)
      stateMap.delete(el)
    }
  }
}
