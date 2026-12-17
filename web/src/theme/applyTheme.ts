import { STYLE_PRESETS } from './presets'
import type { DensityMode, StyleId, ThemeConfig } from './types'

function mixHex(hex1: string, hex2: string, weight: number): string {
  const c1 = hex1.replace('#', '')
  const c2 = hex2.replace('#', '')
  const r1 = parseInt(c1.slice(0, 2), 16)
  const g1 = parseInt(c1.slice(2, 4), 16)
  const b1 = parseInt(c1.slice(4, 6), 16)
  const r2 = parseInt(c2.slice(0, 2), 16)
  const g2 = parseInt(c2.slice(2, 4), 16)
  const b2 = parseInt(c2.slice(4, 6), 16)
  const r = Math.round(r1 * (1 - weight) + r2 * weight)
  const g = Math.round(g1 * (1 - weight) + g2 * weight)
  const b = Math.round(b1 * (1 - weight) + b2 * weight)
  return `#${r.toString(16).padStart(2, '0')}${g.toString(16).padStart(2, '0')}${b.toString(16).padStart(2, '0')}`
}

function buildSemanticScale(name: string, base: string, mixBase: string): Record<string, string> {
  return {
    [`--el-color-${name}`]: base,
    [`--el-color-${name}-light-3`]: mixHex(base, mixBase, 0.3),
    [`--el-color-${name}-light-5`]: mixHex(base, mixBase, 0.5),
    [`--el-color-${name}-light-7`]: mixHex(base, mixBase, 0.72),
    [`--el-color-${name}-light-8`]: mixHex(base, mixBase, 0.82),
    [`--el-color-${name}-light-9`]: mixHex(base, mixBase, 0.9),
    [`--el-color-${name}-dark-2`]: mixHex(base, '#000000', 0.18)
  }
}

const SEMANTIC_PALETTE: Record<
  StyleId,
  { success: string; warning: string; danger: string; info: string; mixBase: string }
> = {
  'linear-precision': {
    success: '#10B981',
    warning: '#D97706',
    danger: '#E11D48',
    info: '#64748B',
    mixBase: '#FFFFFF'
  },
  'zen-ivory': {
    success: '#2E7D63',
    warning: '#B87333',
    danger: '#C24136',
    info: '#747C76',
    mixBase: '#FCFBF8'
  },
  'aether-glass': {
    success: '#10B981',
    warning: '#D97706',
    danger: '#E11D48',
    info: '#64748B',
    mixBase: '#FFFFFF'
  },
  'emerald-cloud': {
    success: '#059669',
    warning: '#D97706',
    danger: '#E11D48',
    info: '#64748B',
    mixBase: '#FFFFFF'
  }
}

const DENSITY_MAP: Record<
  DensityMode,
  { cellPy: string; headerPy: string; controlHeight: string; pad: string; fontSize: string }
> = {
  compact: { cellPy: '6px', headerPy: '7px', controlHeight: '30px', pad: '14px', fontSize: '13px' },
  default: { cellPy: '8px', headerPy: '9px', controlHeight: '32px', pad: '18px', fontSize: '14px' },
  comfortable: { cellPy: '11px', headerPy: '12px', controlHeight: '36px', pad: '22px', fontSize: '14.5px' }
}

const YAHEI_FONT = "'Microsoft YaHei', '微软雅黑', -apple-system, BlinkMacSystemFont, sans-serif"

export function applyThemeToDom(config: ThemeConfig): void {
  const root = document.documentElement
  const preset = STYLE_PRESETS[config.styleId] || STYLE_PRESETS['linear-precision']
  const t = preset.tokens
  const semantic = SEMANTIC_PALETTE[preset.id] || SEMANTIC_PALETTE['linear-precision']

  root.dataset.style = preset.id
  root.dataset.layout = config.menuLayout
  root.dataset.density = config.density
  root.classList.remove('dark')
  root.classList.toggle('slim-color-weak', config.colorWeak)

  const density = DENSITY_MAP[config.density] || DENSITY_MAP.default
  const radius = `${config.radius}px`
  const radiusLg = `${Math.min(config.radius + 4, 16)}px`
  const primary = config.primaryColor || preset.defaultPrimary
  const isSolidActive = preset.id === 'aether-glass'
  const primarySoft = mixHex(primary, semantic.mixBase, 0.9)
  const primarySoftStrong = mixHex(primary, semantic.mixBase, 0.82)

  const vars: Record<string, string> = {
    '--slim-font-sans': YAHEI_FONT,
    '--slim-font-display': YAHEI_FONT,
    '--slim-primary': primary,
    '--slim-primary-soft': primarySoft,
    '--slim-primary-soft-strong': primarySoftStrong,
    '--slim-success': semantic.success,
    '--slim-success-soft': mixHex(semantic.success, semantic.mixBase, 0.9),
    '--slim-warning': semantic.warning,
    '--slim-warning-soft': mixHex(semantic.warning, semantic.mixBase, 0.9),
    '--slim-danger': semantic.danger,
    '--slim-danger-soft': mixHex(semantic.danger, semantic.mixBase, 0.9),
    '--slim-info': semantic.info,
    '--slim-info-soft': mixHex(semantic.info, semantic.mixBase, 0.9),
    '--slim-bg-canvas': t.bgCanvas,
    '--slim-bg-surface': t.bgSurface,
    '--slim-bg-subtle': t.bgSubtle,
    '--slim-bg-sidebar': t.bgSidebar,
    '--slim-sidebar-text': t.sidebarText,
    '--slim-sidebar-hover': t.sidebarHover,
    '--slim-sidebar-active-bg': isSolidActive ? primary : primarySoft,
    '--slim-sidebar-active-text': isSolidActive ? '#FFFFFF' : mixHex(primary, '#000000', 0.18),
    '--slim-border': t.border,
    '--slim-border-strong': t.borderStrong,
    '--slim-text-primary': t.textPrimary,
    '--slim-text-secondary': t.textSecondary,
    '--slim-text-muted': t.textMuted,
    '--slim-shadow-card': t.shadowCard,
    '--slim-glass-blur': t.glassBlur,
    '--slim-canvas-gradient': t.canvasGradient || 'none',
    '--slim-radius': radius,
    '--slim-radius-lg': radiusLg,
    '--slim-cell-py': density.cellPy,
    '--slim-header-py': density.headerPy,
    '--slim-control-height': density.controlHeight,
    '--slim-pad': density.pad,
    '--slim-font-size': density.fontSize,

    // Element Plus 全局字体、组件高度与完整主题语义色板同步
    '--el-font-family': YAHEI_FONT,
    '--el-font-size-base': density.fontSize,
    '--el-component-size': density.controlHeight,
    ...buildSemanticScale('primary', primary, semantic.mixBase),
    ...buildSemanticScale('success', semantic.success, semantic.mixBase),
    ...buildSemanticScale('warning', semantic.warning, semantic.mixBase),
    ...buildSemanticScale('danger', semantic.danger, semantic.mixBase),
    ...buildSemanticScale('info', semantic.info, semantic.mixBase),
    '--el-border-radius-base': radius,
    '--el-border-radius-small': `${Math.max(config.radius - 2, 0)}px`,
    '--el-bg-color': t.bgSurface,
    '--el-bg-color-overlay': '#FFFFFF',
    '--el-border-color': t.border,
    '--el-border-color-light': t.border,
    '--el-text-color-primary': t.textPrimary,
    '--el-text-color-regular': t.textSecondary,
    '--el-text-color-secondary': t.textMuted
  }

  for (const [k, v] of Object.entries(vars)) {
    root.style.setProperty(k, v)
  }
}
