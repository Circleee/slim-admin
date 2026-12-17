import type { MenuNode } from '@/api/system'

export const moduleMenuCache = new Map<string, MenuNode[]>()

export function clearSlimMenuCache(moduleCode?: string): void {
  if (moduleCode) {
    moduleMenuCache.delete(moduleCode.trim())
  } else {
    moduleMenuCache.clear()
  }
}
