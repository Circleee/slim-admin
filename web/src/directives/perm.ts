import { watch, type Directive, type DirectiveBinding, type WatchStopHandle } from 'vue'
import { useUserStore } from '@/stores/user'

export type PermValue = string | string[] | undefined | null

interface PermState {
  anchor: Comment | null
  binding: DirectiveBinding<PermValue>
  stop: WatchStopHandle
}

const stateMap = new WeakMap<HTMLElement, PermState>()

function checkAllowed(value: PermValue, requireAll: boolean): boolean {
  if (!value) return true
  const userStore = useUserStore()
  if (Array.isArray(value)) {
    const codes = value.filter(Boolean)
    if (codes.length === 0) return true
    return requireAll ? codes.every((c) => userStore.hasPerm(c)) : codes.some((c) => userStore.hasPerm(c))
  }
  return userStore.hasPerm(String(value))
}

function applyPerm(el: HTMLElement, state: PermState) {
  const allowed = checkAllowed(state.binding.value, Boolean(state.binding.modifiers.all))
  if (!allowed) {
    if (el.parentNode && !state.anchor) {
      const anchor = document.createComment('v-perm')
      el.parentNode.replaceChild(anchor, el)
      state.anchor = anchor
    }
  } else if (state.anchor) {
    if (state.anchor.parentNode) {
      state.anchor.parentNode.replaceChild(el, state.anchor)
    }
    state.anchor = null
  }
}

/**
 * 按钮/元素级 RBAC 权限指令（响应式监听权限变更，无权时移出 DOM，有权时自动恢复）
 */
export const permDirective: Directive<HTMLElement, PermValue> = {
  mounted(el, binding) {
    const userStore = useUserStore()
    const state: PermState = {
      anchor: null,
      binding,
      stop: () => {}
    }
    state.stop = watch(
      () => userStore.permissions,
      () => applyPerm(el, state),
      { deep: false }
    )
    stateMap.set(el, state)
    applyPerm(el, state)
  },
  updated(el, binding) {
    const state = stateMap.get(el)
    if (!state) return
    state.binding = binding
    applyPerm(el, state)
  },
  unmounted(el) {
    const state = stateMap.get(el)
    if (!state) return
    state.stop()
    if (state.anchor && state.anchor.parentNode) {
      state.anchor.parentNode.removeChild(state.anchor)
    }
    stateMap.delete(el)
  }
}
