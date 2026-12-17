<script setup lang="ts">
import { useI18n } from 'vue-i18n'
import { ElMessage } from 'element-plus'
import { useThemeStore } from '@/stores/theme'
import { BRAND_COLOR_SWATCHES, STYLE_LIST } from '@/theme/presets'
import type { DensityMode, MenuLayout } from '@/theme/types'

const themeStore = useThemeStore()
const { t } = useI18n()

function handleSave() {
  themeStore.saveConfig()
  themeStore.drawerVisible = false
  ElMessage.success(t('theme.saved'))
}

const LAYOUT_OPTIONS: { id: MenuLayout; label: string }[] = [
  { id: 'side', label: '左侧菜单' },
  { id: 'top', label: '顶部菜单' },
  { id: 'mix', label: '顶+左混合' }
]

const DENSITY_OPTIONS: { id: DensityMode; label: string }[] = [
  { id: 'compact', label: '紧致' },
  { id: 'default', label: '标准' },
  { id: 'comfortable', label: '舒适' }
]

const RADIUS_OPTIONS = [
  { value: 0, label: '0px' },
  { value: 4, label: '4px' },
  { value: 8, label: '8px' },
  { value: 12, label: '12px' }
]
</script>

<template>
  <el-drawer v-model="themeStore.drawerVisible" :title="t('theme.title')" size="390px" append-to-body>
    <div class="drawer-content">
      <!-- 1. 4 套视觉风格切换 -->
      <section class="cfg-section">
        <div class="cfg-title">
          <span>视觉风格</span>
        </div>
        <div class="style-grid">
          <button
            v-for="item in STYLE_LIST"
            :key="item.id"
            class="style-item"
            :class="{ active: themeStore.config.styleId === item.id }"
            @click="themeStore.selectStyle(item.id, false)"
          >
            <div class="style-name">{{ item.name }}</div>
            <div class="swatch-strip">
              <span
                v-for="(hex, idx) in item.swatches"
                :key="idx"
                class="swatch-dot"
                :style="{ background: hex }"
              />
            </div>
          </button>
        </div>
      </section>

      <!-- 2. 导航布局 -->
      <section class="cfg-section">
        <div class="cfg-title">
          <span>导航布局</span>
        </div>
        <div class="layout-grid">
          <button
            v-for="opt in LAYOUT_OPTIONS"
            :key="opt.id"
            class="layout-card"
            :class="{ active: themeStore.config.menuLayout === opt.id }"
            @click="themeStore.setMenuLayout(opt.id)"
          >
            <div class="layout-thumb" :class="`thumb-${opt.id}`">
              <span v-if="opt.id !== 'top'" class="t-side" />
              <span class="t-body">
                <span class="t-top" />
                <span class="t-main" />
              </span>
            </div>
            <div class="layout-lbl">{{ opt.label }}</div>
          </button>
        </div>
      </section>

      <!-- 3. 品牌主色 -->
      <section class="cfg-section">
        <div class="cfg-title">
          <span>品牌强调色</span>
        </div>
        <div class="color-row">
          <button
            v-for="c in BRAND_COLOR_SWATCHES"
            :key="c.value"
            class="color-dot"
            :title="c.name"
            :style="{ background: c.value }"
            :class="{ active: themeStore.config.primaryColor.toLowerCase() === c.value.toLowerCase() }"
            @click="themeStore.setPrimaryColor(c.value)"
          />
          <el-color-picker v-model="themeStore.config.primaryColor" size="small" />
        </div>
      </section>

      <!-- 4. 密度与圆角 -->
      <section class="cfg-section">
        <div class="cfg-title"><span>界面密度</span></div>
        <div class="seg-row">
          <button
            v-for="d in DENSITY_OPTIONS"
            :key="d.id"
            class="seg-btn"
            :class="{ active: themeStore.config.density === d.id }"
            @click="themeStore.setDensity(d.id)"
          >
            {{ d.label }}
          </button>
        </div>
      </section>

      <section class="cfg-section">
        <div class="cfg-title"><span>全局圆角</span></div>
        <div class="seg-row">
          <button
            v-for="r in RADIUS_OPTIONS"
            :key="r.value"
            class="seg-btn"
            :class="{ active: themeStore.config.radius === r.value }"
            @click="themeStore.config.radius = r.value"
          >
            {{ r.label }}
          </button>
        </div>
      </section>

      <!-- 5. 界面显示开关 -->
      <section class="cfg-section">
        <div class="cfg-title"><span>界面显示</span></div>
        <div class="switch-list">
          <div class="switch-row">
            <span>{{ t('theme.showTabs') }}</span>
            <el-switch v-model="themeStore.config.showTabs" size="small" />
          </div>
          <div class="switch-row">
            <span>{{ t('theme.showBreadcrumb') }}</span>
            <el-switch v-model="themeStore.config.showBreadcrumb" size="small" />
          </div>
          <div class="switch-row">
            <span>{{ t('theme.colorWeak') }}</span>
            <el-switch v-model="themeStore.config.colorWeak" size="small" />
          </div>
        </div>
      </section>

      <el-button type="primary" style="width: 100%; margin-top: 8px" @click="handleSave">
        {{ t('common.save') }}
      </el-button>
    </div>
  </el-drawer>
</template>

<style lang="scss" scoped>
.drawer-content {
  display: flex;
  flex-direction: column;
  gap: 18px;
  padding-bottom: 12px;
}

.cfg-section {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.cfg-title {
  @include flex-between;
  font-size: 13px;
  font-weight: 600;
  color: var(--slim-text-primary);
}

.style-grid,
.layout-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
}

.style-item,
.layout-card {
  @include subtle-panel(10px);
  text-align: left;
  color: var(--slim-text-primary);
  cursor: pointer;
  transition:
    border-color 0.15s ease,
    background-color 0.15s ease,
    box-shadow 0.15s ease;

  &:hover {
    border-color: var(--slim-primary);
  }

  &.active {
    border-color: var(--slim-primary);
    background: var(--slim-primary-soft);
    box-shadow: inset 0 0 0 1px var(--slim-primary);
  }
}

.style-name {
  font-size: 12.5px;
  font-weight: 600;
  margin-bottom: 8px;
}

.swatch-strip {
  display: flex;
  gap: 4px;
}

.swatch-dot {
  width: 13px;
  height: 13px;
  border-radius: 50%;
  border: 1px solid rgba(128, 128, 128, 0.3);
}

.layout-thumb {
  height: 44px;
  border-radius: 4px;
  border: 1px solid var(--slim-border-strong);
  background: var(--slim-bg-surface);
  display: flex;
  overflow: hidden;
  margin-bottom: 8px;

  &.thumb-top .t-top,
  &.thumb-mix .t-top {
    background: var(--slim-primary);
    opacity: 0.78;
  }
}

.t-rail {
  width: 10px;
  background: var(--slim-primary);
}

.t-side {
  width: 24px;
  background: var(--slim-bg-sidebar);
  border-right: 1px solid var(--slim-border);
}

.t-body {
  flex: 1;
  display: flex;
  flex-direction: column;
}

.t-top {
  height: 11px;
  background: var(--slim-bg-subtle);
  border-bottom: 1px solid var(--slim-border);
}

.t-main {
  flex: 1;
}

.layout-lbl {
  font-size: 12px;
  font-weight: 600;
}

.color-row {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.color-dot {
  width: 22px;
  height: 22px;
  border-radius: 50%;
  border: 2px solid transparent;
  cursor: pointer;

  @include motion-ok {
    transition: transform 0.12s ease;

    &:hover {
      transform: scale(1.12);
    }
  }

  &.active {
    border-color: var(--slim-text-primary);
    box-shadow: 0 0 0 2px var(--slim-bg-surface) inset;
  }
}

.seg-row {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(70px, 1fr));
  gap: 6px;
}

.seg-btn {
  @include subtle-panel;
  height: 30px;
  color: var(--slim-text-secondary);
  font-size: 11.5px;
  cursor: pointer;
  transition:
    background-color 0.14s ease,
    border-color 0.14s ease,
    color 0.14s ease;

  &.active {
    background: var(--slim-primary);
    color: #fff;
    border-color: var(--slim-primary);
    font-weight: 600;
  }
}

.switch-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.switch-row {
  @include flex-between;
  font-size: 12.5px;
  color: var(--slim-text-secondary);
}
</style>
