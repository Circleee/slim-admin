import type { StyleId, StylePreset } from './types'

export const STYLE_PRESETS: Record<StyleId, StylePreset> = {
  'linear-precision': {
    id: 'linear-precision',
    name: '精密工业灰',
    enName: 'Linear Precision',
    tagline: '冷灰通透画布 + 晴空湛蓝主色 · 高清晰层次对比',
    defaultPrimary: '#2563EB',
    defaultRadius: 8,
    defaultLayout: 'side',
    defaultDensity: 'default',
    swatches: ['#0F172A', '#2563EB', '#F1F5F9', '#CBD5E1'],
    tokens: {
      bgCanvas: '#F1F5F9',
      bgSurface: '#FFFFFF',
      bgSubtle: '#F8FAFC',
      bgSidebar: '#FCFDFF',
      sidebarText: '#475569',
      sidebarHover: '#F1F5F9',
      sidebarActiveBg: '#EFF6FF',
      sidebarActiveText: '#2563EB',
      border: '#E2E8F0',
      borderStrong: '#CBD5E1',
      textPrimary: '#0F172A',
      textSecondary: '#475569',
      textMuted: '#526071',
      shadowCard: '0 1px 2px rgba(15, 23, 42, 0.04), 0 4px 12px -2px rgba(15, 23, 42, 0.04)',
      fontDisplay: "'Microsoft YaHei', '微软雅黑', sans-serif",
      glassBlur: '0px'
    }
  },
  'zen-ivory': {
    id: 'zen-ivory',
    name: '东方温润纸',
    enName: 'Zen Ivory',
    tagline: '宣纸米白护眼画布 + 松柏黛青主色 · 温润低疲劳阅读',
    defaultPrimary: '#1E6B5C',
    defaultRadius: 10,
    defaultLayout: 'side',
    defaultDensity: 'comfortable',
    swatches: ['#F2EFE8', '#FCFBF8', '#1E6B5C', '#B87333'],
    tokens: {
      bgCanvas: '#F2EFE8',
      bgSurface: '#FCFBF8',
      bgSubtle: '#F6F3EC',
      bgSidebar: '#F9F6F0',
      sidebarText: '#555E58',
      sidebarHover: '#EFECE3',
      sidebarActiveBg: '#E6F2EE',
      sidebarActiveText: '#1E6B5C',
      border: '#E2DCD0',
      borderStrong: '#D2CAB9',
      textPrimary: '#202623',
      textSecondary: '#555E58',
      textMuted: '#5E6660',
      shadowCard: '0 1px 3px rgba(62, 52, 34, 0.04), 0 4px 14px -2px rgba(62, 52, 34, 0.05)',
      fontDisplay: "'Microsoft YaHei', '微软雅黑', sans-serif",
      glassBlur: '0px'
    }
  },
  'aether-glass': {
    id: 'aether-glass',
    name: '琉璃轻拟态',
    enName: 'Aether Glass',
    tagline: '冰蓝弥散光晕 + 克制磨砂玻璃 · 空间通透质感',
    defaultPrimary: '#4F46E5',
    defaultRadius: 12,
    defaultLayout: 'side',
    defaultDensity: 'default',
    swatches: ['#DBEAFE', '#C7D2FE', '#4F46E5', '#FFFFFF'],
    tokens: {
      bgCanvas: '#EDF2FB',
      bgSurface: 'rgba(255, 255, 255, 0.86)',
      bgSubtle: 'rgba(255, 255, 255, 0.68)',
      bgSidebar: 'rgba(255, 255, 255, 0.78)',
      sidebarText: '#475569',
      sidebarHover: 'rgba(255, 255, 255, 0.82)',
      sidebarActiveBg: '#4F46E5',
      sidebarActiveText: '#FFFFFF',
      border: 'rgba(148, 163, 184, 0.24)',
      borderStrong: 'rgba(99, 102, 241, 0.34)',
      textPrimary: '#0F172A',
      textSecondary: '#475569',
      textMuted: '#526071',
      shadowCard: '0 8px 24px -4px rgba(37, 99, 235, 0.08), inset 0 1px 0 rgba(255, 255, 255, 0.92)',
      fontDisplay: "'Microsoft YaHei', '微软雅黑', sans-serif",
      glassBlur: '16px',
      canvasGradient:
        'radial-gradient(circle at 12% 16%, rgba(147, 197, 253, 0.42), transparent 46%), radial-gradient(circle at 88% 14%, rgba(165, 180, 252, 0.3), transparent 48%), linear-gradient(135deg, #EEF4FF 0%, #E6F2FE 55%, #F2F5FF 100%)'
    }
  },
  'emerald-cloud': {
    id: 'emerald-cloud',
    name: '翡翠敏捷云',
    enName: 'Emerald Cloud',
    tagline: '清爽翡翠青 + 云雾轻绿画布 · 现代轻量级后台',
    defaultPrimary: '#059669',
    defaultRadius: 8,
    defaultLayout: 'side',
    defaultDensity: 'default',
    swatches: ['#064E3B', '#059669', '#EFF6F3', '#0D9488'],
    tokens: {
      bgCanvas: '#EFF6F3',
      bgSurface: '#FFFFFF',
      bgSubtle: '#F4FAF7',
      bgSidebar: '#FAFDFC',
      sidebarText: '#475569',
      sidebarHover: '#ECF5F1',
      sidebarActiveBg: '#ECFDF5',
      sidebarActiveText: '#059669',
      border: '#DCE9E3',
      borderStrong: '#BDD7CC',
      textPrimary: '#0F172A',
      textSecondary: '#475569',
      textMuted: '#4D615A',
      shadowCard: '0 1px 2px rgba(6, 78, 59, 0.04), 0 4px 12px -2px rgba(6, 78, 59, 0.04)',
      fontDisplay: "'Microsoft YaHei', '微软雅黑', sans-serif",
      glassBlur: '0px'
    }
  }
}

export const STYLE_LIST: StylePreset[] = [
  STYLE_PRESETS['linear-precision'],
  STYLE_PRESETS['zen-ivory'],
  STYLE_PRESETS['aether-glass'],
  STYLE_PRESETS['emerald-cloud']
]

export const BRAND_COLOR_SWATCHES = [
  { name: '晴空湛蓝', value: '#2563EB' },
  { name: '精密靛蓝', value: '#4F46E5' },
  { name: '松柏黛青', value: '#1E6B5C' },
  { name: '翡翠青绿', value: '#059669' },
  { name: '石墨深灰', value: '#18181B' },
  { name: '朱砂陶红', value: '#C85A32' }
]
