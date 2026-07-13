/// <reference types="vite/client" />

import type { Directive } from 'vue'
import type { CopyValue, DebounceValue, PermValue, ThrottleValue } from '@/directives'

declare global {
  const __APP_BUILD_TIME__: string
}

declare module '*.vue' {
  import type { DefineComponent } from 'vue'
  const component: DefineComponent<Record<string, unknown>, Record<string, unknown>, unknown>
  export default component
}

declare module 'vue' {
  export interface GlobalDirectives {
    vPerm: Directive<HTMLElement, PermValue>
    vCopy: Directive<HTMLElement, CopyValue>
    vDebounce: Directive<HTMLElement, DebounceValue>
    vThrottle: Directive<HTMLElement, ThrottleValue>
  }
}
