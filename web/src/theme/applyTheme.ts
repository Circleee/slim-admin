import type { ThemeConfig } from './types'

export function applyTheme(config: ThemeConfig) {
  const root = document.documentElement
  root.style.setProperty('--fa-primary', config.primaryColor || '#2563eb')
  root.dataset.theme = config.styleId
}
