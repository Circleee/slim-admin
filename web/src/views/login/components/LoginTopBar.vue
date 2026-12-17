<script setup lang="ts">
import SlimBrandLogo from '@/components/common/SlimBrandLogo.vue'
import type { LoginThemePalette, LoginVisualMode } from '../loginTheme'

defineProps<{
  palette: LoginThemePalette
  visualMode: LoginVisualMode
}>()

const emit = defineEmits<{
  'select-mode': [mode: LoginVisualMode]
}>()

const MODE_OPTIONS: { id: LoginVisualMode; label: string }[] = [
  { id: 'isometric', label: '全景等距' },
  { id: 'editorial', label: '建筑光影' }
]
</script>

<template>
  <header class="top-bar" :class="{ 'is-editorial': visualMode === 'editorial' }">
    <div class="brand-logo">
      <SlimBrandLogo
        class="logo-mark"
        :size="visualMode === 'isometric' ? 40 : 36"
        variant="light"
        :primary-color="palette.logoLeft"
        :accent-color="palette.logoTop"
        :deep-color="palette.logoRight"
      />
      <span class="logo-name">SlimAdmin</span>
      <span class="logo-divider" aria-hidden="true" />
      <span class="logo-caption">通用后台管理平台</span>
    </div>

    <div class="top-actions">
      <div class="mode-switcher" role="group" aria-label="切换登录页视觉风格">
        <button
          v-for="opt in MODE_OPTIONS"
          :key="opt.id"
          type="button"
          class="mode-btn"
          :class="{ active: visualMode === opt.id }"
          :aria-pressed="visualMode === opt.id"
          @click="emit('select-mode', opt.id)"
        >
          {{ opt.label }}
        </button>
      </div>

      <div v-if="visualMode === 'isometric'" class="top-status">
        <span class="status-dot" aria-hidden="true" />
        <span>安全 · 高效 · 可扩展</span>
      </div>
    </div>
  </header>
</template>

<style lang="scss" scoped>
.top-bar {
  position: relative;
  z-index: 3;
  width: 100%;
  padding: 24px var(--edge-px) 0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.brand-logo {
  display: inline-flex;
  align-items: center;
  gap: 12px;
}

.logo-name {
  font-size: 20px;
  font-weight: 700;
  color: #ffffff;
  letter-spacing: 0.02em;
}

.logo-divider {
  width: 1px;
  height: 16px;
  background: rgba(255, 255, 255, 0.3);
}

.logo-caption {
  font-size: 13.5px;
  color: var(--lg-logo-caption);
  letter-spacing: 0.04em;
}

.top-actions {
  display: inline-flex;
  align-items: center;
  gap: 10px;
}

.mode-switcher {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  padding: 3px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.11);
  border: 1px solid rgba(255, 255, 255, 0.2);
  backdrop-filter: blur(10px);
  -webkit-backdrop-filter: blur(10px);
}

.mode-btn {
  border: 0;
  min-height: 26px;
  padding: 5px 11px;
  border-radius: 999px;
  background: transparent;
  color: rgba(255, 255, 255, 0.8);
  font-family: var(--slim-font-sans);
  font-size: 12.5px;
  font-weight: 500;
  line-height: 1.3;
  cursor: pointer;
  transition:
    background-color 0.18s ease,
    color 0.18s ease,
    box-shadow 0.18s ease;

  &:hover {
    color: #ffffff;
  }

  &.active {
    background: rgba(255, 255, 255, 0.94);
    color: #0f172a;
    font-weight: 600;
    box-shadow: 0 2px 8px rgba(15, 23, 42, 0.18);
  }

  &:focus-visible {
    outline: 2px solid #ffffff;
    outline-offset: 2px;
  }
}

.top-status {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 6px 14px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.1);
  border: 1px solid rgba(255, 255, 255, 0.18);
  backdrop-filter: blur(10px);
  -webkit-backdrop-filter: blur(10px);
  font-size: 12.5px;
  color: rgba(255, 255, 255, 0.92);
  letter-spacing: 0.06em;
}

.status-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--lg-status-dot);
  box-shadow: 0 0 0 3px var(--lg-status-dot-ring);
}

/* 建筑光影大字排印模式顶栏样式 */
.top-bar.is-editorial {
  padding-top: 28px;

  .logo-name {
    letter-spacing: 0.05em;
  }

  .logo-caption {
    color: rgba(226, 234, 244, 0.8);
    letter-spacing: 0.08em;
  }

  .mode-switcher {
    background: rgba(15, 23, 42, 0.36);
    border-color: rgba(255, 255, 255, 0.22);
  }

  .mode-btn.active {
    background: #ffffff;
    color: #0f172a;
  }
}

@media (max-height: 780px) {
  .top-bar,
  .top-bar.is-editorial {
    padding-top: 16px;
  }
}

@media (max-height: 660px) {
  .top-bar,
  .top-bar.is-editorial {
    padding-top: 12px;
  }

  .logo-mark {
    width: 34px !important;
    height: 34px !important;
  }

  .logo-name {
    font-size: 18px;
  }
}

@media (max-width: 960px) {
  .top-bar,
  .top-bar.is-editorial {
    padding: 18px 20px 0;
  }

  .top-status,
  .logo-divider,
  .logo-caption {
    display: none;
  }
}

@media (max-width: 520px) {
  .top-bar,
  .top-bar.is-editorial {
    flex-wrap: wrap;
    gap: 10px;
  }

  .mode-btn {
    padding: 4px 8px;
    font-size: 12px;
  }
}
</style>
