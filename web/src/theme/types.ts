export type StyleId = 'linear-precision' | 'zen-ivory' | 'aether-glass' | 'emerald-cloud'

export type MenuLayout = 'side' | 'top' | 'mix'

export type DensityMode = 'compact' | 'default' | 'comfortable'

export interface StyleTokens {
  bgCanvas: string
  bgSurface: string
  bgSubtle: string
  bgSidebar: string
  sidebarText: string
  sidebarHover: string
  sidebarActiveBg: string
  sidebarActiveText: string
  border: string
  borderStrong: string
  textPrimary: string
  textSecondary: string
  textMuted: string
  shadowCard: string
  fontDisplay: string
  glassBlur: string
  canvasGradient?: string
}

export interface StylePreset {
  id: StyleId
  name: string
  enName: string
  tagline: string
  defaultPrimary: string
  defaultRadius: number
  defaultLayout: MenuLayout
  defaultDensity: DensityMode
  swatches: string[]
  tokens: StyleTokens
}

export interface ThemeConfig {
  styleId: StyleId
  menuLayout: MenuLayout
  primaryColor: string
  density: DensityMode
  radius: number
  sidebarCollapsed: boolean
  showTabs: boolean
  showBreadcrumb: boolean
  colorWeak: boolean
}
