import { defineStore } from 'pinia'
import { ref, watch } from 'vue'
import { applyThemeToDom } from '@/theme/applyTheme'
import { STYLE_PRESETS } from '@/theme/presets'
import type { DensityMode, MenuLayout, StyleId, ThemeConfig } from '@/theme/types'

const STORAGE_KEY = 'slim-admin-theme-v3'

export function createDefaultThemeConfig(): ThemeConfig {
  const linear = STYLE_PRESETS['linear-precision']
  return {
    styleId: 'linear-precision',
    menuLayout: linear.defaultLayout,
    primaryColor: linear.defaultPrimary,
    density: linear.defaultDensity,
    radius: linear.defaultRadius,
    sidebarCollapsed: false,
    showTabs: true,
    showBreadcrumb: true,
    colorWeak: false
  }
}

function loadSavedConfig(): ThemeConfig {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    if (!raw) return createDefaultThemeConfig()
    const merged = { ...createDefaultThemeConfig(), ...JSON.parse(raw) }
    if (!(merged.styleId in STYLE_PRESETS)) {
      merged.styleId = 'linear-precision'
      merged.primaryColor = STYLE_PRESETS['linear-precision'].defaultPrimary
    }
    if (!['side', 'top', 'mix'].includes(merged.menuLayout)) {
      merged.menuLayout = 'side'
    }
    return merged
  } catch {
    return createDefaultThemeConfig()
  }
}

export const useThemeStore = defineStore('theme', () => {
  const config = ref<ThemeConfig>(loadSavedConfig())
  const drawerVisible = ref(false)

  function sync() {
    applyThemeToDom(config.value)
    localStorage.setItem(STORAGE_KEY, JSON.stringify(config.value))
  }

  watch(config, sync, { deep: true, immediate: true })

  function selectStyle(styleId: StyleId, keepCurrentLayout = false) {
    const preset = STYLE_PRESETS[styleId]
    if (!preset) return
    config.value.styleId = styleId
    config.value.primaryColor = preset.defaultPrimary
    config.value.radius = preset.defaultRadius
    config.value.density = preset.defaultDensity
    if (!keepCurrentLayout) {
      config.value.menuLayout = preset.defaultLayout
    }
  }

  function setMenuLayout(layout: MenuLayout) {
    config.value.menuLayout = layout
  }

  function setPrimaryColor(color: string) {
    config.value.primaryColor = color
  }

  function setDensity(density: DensityMode) {
    config.value.density = density
  }

  function toggleSidebar() {
    config.value.sidebarCollapsed = !config.value.sidebarCollapsed
  }

  function saveConfig() {
    sync()
  }

  function resetDefault() {
    config.value = createDefaultThemeConfig()
  }

  return {
    config,
    drawerVisible,
    selectStyle,
    setMenuLayout,
    setPrimaryColor,
    setDensity,
    toggleSidebar,
    saveConfig,
    resetDefault
  }
})
