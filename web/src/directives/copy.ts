import type { Directive, DirectiveBinding } from 'vue'
import { ElMessage } from 'element-plus'

export interface CopyOptions {
  text: string | number | (() => string | number)
  message?: string
  silent?: boolean
}

export type CopyValue = string | number | (() => string | number) | CopyOptions | null | undefined

interface CopyState {
  eventName: string
  binding: DirectiveBinding<CopyValue>
  handler: () => void
}

const stateMap = new WeakMap<HTMLElement, CopyState>()

async function writeClipboard(text: string): Promise<boolean> {
  if (navigator.clipboard?.writeText) {
    try {
      await navigator.clipboard.writeText(text)
      return true
    } catch {
      // HTTP 内网或受限环境降级到 execCommand
    }
  }
  const area = document.createElement('textarea')
  area.value = text
  area.setAttribute('readonly', '')
  area.style.cssText = 'position:fixed;top:-9999px;left:-9999px;opacity:0'
  document.body.appendChild(area)
  area.select()
  const ok = document.execCommand('copy')
  document.body.removeChild(area)
  return ok
}

function resolvePayload(binding: DirectiveBinding<CopyValue>) {
  const raw = binding.value
  const isObj = typeof raw === 'object' && raw !== null
  const source = isObj ? raw.text : raw
  const resolved = typeof source === 'function' ? source() : source
  const text = resolved === null || resolved === undefined ? '' : String(resolved)
  const silent = Boolean(binding.modifiers.silent || (isObj && raw.silent))
  const message = (isObj && raw.message) || '已复制到剪贴板'
  return { text, silent, message }
}

function resolveEventName(binding: DirectiveBinding<CopyValue>): string {
  return binding.arg || (binding.modifiers.dblclick ? 'dblclick' : 'click')
}

function bind(el: HTMLElement, binding: DirectiveBinding<CopyValue>) {
  const eventName = resolveEventName(binding)
  const state: CopyState = {
    eventName,
    binding,
    handler: async () => {
      const { text, silent, message } = resolvePayload(state.binding)
      if (!text) {
        if (!silent) ElMessage.warning('暂无可复制内容')
        return
      }
      const ok = await writeClipboard(text)
      if (!silent) {
        if (ok) ElMessage.success(message)
        else ElMessage.error('复制失败，请手动选中复制')
      }
    }
  }
  el.addEventListener(eventName, state.handler)
  stateMap.set(el, state)
}

/**
 * 一键/双击复制指令：v-copy="text" | v-copy.dblclick="text" | v-copy="{ text, message, silent }"
 */
export const copyDirective: Directive<HTMLElement, CopyValue> = {
  mounted(el, binding) {
    bind(el, binding)
  },
  updated(el, binding) {
    const state = stateMap.get(el)
    if (!state) return bind(el, binding)
    const nextEvent = resolveEventName(binding)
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
