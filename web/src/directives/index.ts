import type { App } from 'vue'
import { copyDirective } from './copy'
import { debounceDirective } from './debounce'
import { permDirective } from './perm'
import { throttleDirective } from './throttle'

export function setupDirectives(app: App) {
  app.directive('perm', permDirective)
  app.directive('copy', copyDirective)
  app.directive('debounce', debounceDirective)
  app.directive('throttle', throttleDirective)
}

export type { CopyOptions, CopyValue } from './copy'
export type { DebounceOptions, DebounceValue } from './debounce'
export type { PermValue } from './perm'
export type { ThrottleOptions, ThrottleValue } from './throttle'
