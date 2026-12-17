<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import LoginAuthCard from './components/LoginAuthCard.vue'
import LoginBackdrop from './components/LoginBackdrop.vue'
import LoginEditorialBackdrop from './components/LoginEditorialBackdrop.vue'
import LoginIsoScene from './components/LoginIsoScene.vue'
import LoginTopBar from './components/LoginTopBar.vue'
import {
  DEFAULT_EDITORIAL_PALETTE,
  DEFAULT_LOGIN_PALETTE,
  LOGIN_CSS_VARS,
  LOGIN_VISUAL_MODE_KEY,
  type LoginVisualMode
} from './loginTheme'

function readSavedVisualMode(): LoginVisualMode {
  try {
    const raw = localStorage.getItem(LOGIN_VISUAL_MODE_KEY)
    if (raw === 'isometric' || raw === 'editorial') return raw
  } catch {
    // ignore storage errors
  }
  return 'isometric'
}

const currentYear = new Date().getFullYear()
const animationsPaused = ref(false)
const visualMode = ref<LoginVisualMode>(readSavedVisualMode())

function handleSelectMode(mode: LoginVisualMode) {
  if (visualMode.value === mode) return
  visualMode.value = mode
  if (mode !== 'isometric') {
    stopParallaxFrame()
    currentX = 0
    currentY = 0
    targetX = 0
    targetY = 0
  }
  try {
    localStorage.setItem(LOGIN_VISUAL_MODE_KEY, mode)
  } catch {
    // ignore storage errors
  }
}

// 隔离到装饰图层的轻量视差（仅在全景等距模式运行）
const backdropRef = ref<InstanceType<typeof LoginBackdrop> | null>(null)
const isoSceneRef = ref<InstanceType<typeof LoginIsoScene> | null>(null)

let rafId = 0
let currentX = 0
let currentY = 0
let targetX = 0
let targetY = 0
let reducedMotion = false
let motionQuery: MediaQueryList | null = null

function applyParallax(x: number, y: number) {
  backdropRef.value?.setParallax(x, y)
  isoSceneRef.value?.setParallax(x, y)
}

function stopParallaxFrame() {
  if (rafId) {
    window.cancelAnimationFrame(rafId)
    rafId = 0
  }
}

function syncParallax() {
  rafId = 0
  if (reducedMotion || animationsPaused.value || visualMode.value !== 'isometric') return
  currentX += (targetX - currentX) * 0.12
  currentY += (targetY - currentY) * 0.12
  applyParallax(currentX, currentY)
  if (Math.abs(targetX - currentX) > 0.002 || Math.abs(targetY - currentY) > 0.002) {
    rafId = window.requestAnimationFrame(syncParallax)
  }
}

function handlePointerMove(e: PointerEvent) {
  if (
    visualMode.value !== 'isometric' ||
    reducedMotion ||
    animationsPaused.value ||
    e.pointerType !== 'mouse' ||
    window.innerWidth <= 960
  ) {
    return
  }
  targetX = (e.clientX / window.innerWidth - 0.5) * 2
  targetY = (e.clientY / window.innerHeight - 0.5) * 2
  if (!rafId) {
    rafId = window.requestAnimationFrame(syncParallax)
  }
}

function handlePointerLeave() {
  if (visualMode.value !== 'isometric' || reducedMotion || animationsPaused.value) return
  targetX = 0
  targetY = 0
  if (!rafId) {
    rafId = window.requestAnimationFrame(syncParallax)
  }
}

function handleVisibilityChange() {
  animationsPaused.value = document.hidden
  if (document.hidden) {
    stopParallaxFrame()
  }
}

function handleMotionPreferenceChange(e: MediaQueryListEvent) {
  reducedMotion = e.matches
  if (reducedMotion) {
    stopParallaxFrame()
    currentX = 0
    currentY = 0
    targetX = 0
    targetY = 0
    applyParallax(0, 0)
  }
}

onMounted(() => {
  if (typeof window !== 'undefined' && typeof window.matchMedia === 'function') {
    motionQuery = window.matchMedia('(prefers-reduced-motion: reduce)')
    reducedMotion = motionQuery.matches
    motionQuery.addEventListener?.('change', handleMotionPreferenceChange)
  }
  animationsPaused.value = document.hidden
  document.addEventListener('visibilitychange', handleVisibilityChange)
})

onBeforeUnmount(() => {
  stopParallaxFrame()
  document.removeEventListener('visibilitychange', handleVisibilityChange)
  motionQuery?.removeEventListener?.('change', handleMotionPreferenceChange)
})
</script>

<template>
  <div
    class="iso-login-page"
    :class="{ 'is-editorial': visualMode === 'editorial' }"
    :style="LOGIN_CSS_VARS"
    @pointermove="handlePointerMove"
    @pointerleave="handlePointerLeave"
  >
    <!-- 风格 1：2.5D 等距光晕；风格 2：建筑光影画布 -->
    <LoginBackdrop
      v-if="visualMode === 'isometric'"
      ref="backdropRef"
      :palette="DEFAULT_LOGIN_PALETTE"
      :paused="animationsPaused"
    />
    <LoginEditorialBackdrop v-else :palette="DEFAULT_EDITORIAL_PALETTE" />

    <!-- 满宽顶部品牌与风格切换栏 -->
    <LoginTopBar :palette="DEFAULT_LOGIN_PALETTE" :visual-mode="visualMode" @select-mode="handleSelectMode" />

    <!-- 满宽两栏宽屏主舞台 -->
    <main class="login-main">
      <!-- 左侧舞台：按风格切换全景等距中枢或建筑光影大字排印 -->
      <section v-if="visualMode === 'isometric'" class="visual-stage">
        <div class="hero-header">
          <div class="hero-badge">
            <span class="badge-dot" aria-hidden="true" />
            <span>统一身份 · 精细权限 · 高效协同</span>
          </div>
          <h2 class="hero-title">高效协同，智启企业管理</h2>
          <p class="hero-desc">
            集组织架构、角色权限、多端菜单与运行审计于一体，打造清晰、稳健、易扩展的现代化工作台。
          </p>
        </div>

        <LoginIsoScene ref="isoSceneRef" :palette="DEFAULT_LOGIN_PALETTE" :paused="animationsPaused" />

        <div class="feature-pills">
          <div class="feature-pill">
            <span class="pill-dot" />
            <span>精细权限控制</span>
          </div>
          <div class="feature-pill">
            <span class="pill-dot" />
            <span>多维组织管理</span>
          </div>
          <div class="feature-pill">
            <span class="pill-dot" />
            <span>多应用统一接入</span>
          </div>
          <div class="feature-pill">
            <span class="pill-dot" />
            <span>多主题随心切换</span>
          </div>
        </div>
      </section>

      <section v-else class="visual-stage is-editorial-stage">
        <div class="ed-top-rule" aria-hidden="true" />
        <h2 class="ed-hero-title">高效协同，智启企业管理</h2>
        <p class="ed-hero-desc">
          面向中大型企业的统一身份认证、精细化权限治理与可视化业务编排平台，以清晰秩序承载核心运营。
        </p>

        <div class="ed-pillars">
          <div>
            <div class="ed-pillar-title">精细权限控制</div>
            <div class="ed-pillar-desc">角色、菜单与接口级权限闭环审计</div>
          </div>
          <div>
            <div class="ed-pillar-title">多维组织管理</div>
            <div class="ed-pillar-desc">适配集团多层级架构与跨部门协作</div>
          </div>
          <div>
            <div class="ed-pillar-title">实时数据监督</div>
            <div class="ed-pillar-desc">关键业务指标与变更流秒级可观测</div>
          </div>
        </div>
      </section>

      <!-- 右侧共用登录卡实例（切换风格保留已输入内容） -->
      <LoginAuthCard :visual-mode="visualMode" />
    </main>

    <!-- 满宽底部极简页脚 -->
    <footer class="login-footer">
      <span>© {{ currentYear }} SlimAdmin</span>
      <span class="footer-right">企业级通用后台管理平台</span>
    </footer>
  </div>
</template>

<style lang="scss" scoped>
.iso-login-page {
  --edge-px: clamp(28px, 5.2vw, 108px);
  --lg-control-radius: clamp(4px, calc(var(--slim-radius, 8px) + 2px), 12px);
  --lg-card-radius: clamp(8px, calc(var(--slim-radius, 8px) + 8px), 20px);
  --lg-frame-radius: calc(var(--lg-card-radius) + 8px);
  position: relative;
  width: 100%;
  min-height: 100vh;
  min-height: 100dvh;
  overflow-x: hidden;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  font-family: var(--slim-font-sans);
  background: var(--lg-bg-gradient);
}

/* 建筑光影大字排印模式：隔离混合层并压低视觉噪音 */
.iso-login-page.is-editorial {
  isolation: isolate;
  background: var(--ed-bg);

  .login-footer {
    color: rgba(214, 224, 236, 0.72);
    letter-spacing: 0.04em;
  }
}

/* 满宽两栏主舞台 */
.login-main {
  position: relative;
  z-index: 2;
  flex: 1;
  width: 100%;
  padding: 14px var(--edge-px) 20px;
  display: grid;
  grid-template-columns: minmax(0, 1fr) clamp(400px, 27vw, 472px);
  gap: clamp(32px, 4.6vw, 92px);
  align-items: center;
}

/* 左侧全景展示舞台 */
.visual-stage {
  width: 100%;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  animation: stageIn 0.72s cubic-bezier(0.22, 1, 0.36, 1) both;
}

.hero-header {
  max-width: 720px;
}

.hero-badge {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 5px 14px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.11);
  border: 1px solid rgba(255, 255, 255, 0.22);
  font-size: 12.5px;
  color: var(--lg-badge-text);
  letter-spacing: 0.06em;
  margin-bottom: 14px;
  backdrop-filter: blur(8px);
  -webkit-backdrop-filter: blur(8px);
}

.badge-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--lg-badge-dot);
  box-shadow: 0 0 0 3px var(--lg-badge-dot-ring);
}

.hero-title {
  margin: 0 0 10px;
  font-size: clamp(30px, 2.75vw, 46px);
  font-weight: 700;
  line-height: 1.16;
  letter-spacing: 0.015em;
  background: linear-gradient(100deg, #ffffff 0%, #ffffff 55%, var(--lg-hero-title-end) 100%);
  -webkit-background-clip: text;
  background-clip: text;
  color: transparent;
}

.hero-desc {
  margin: 0;
  font-size: 14.5px;
  line-height: 1.65;
  color: var(--lg-hero-desc);
  max-width: 600px;
}

.feature-pills {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-top: 10px;
}

.feature-pill {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 7px 14px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.1);
  border: 1px solid rgba(255, 255, 255, 0.18);
  color: rgba(255, 255, 255, 0.92);
  font-size: 13px;
  letter-spacing: 0.02em;
  backdrop-filter: blur(8px);
  -webkit-backdrop-filter: blur(8px);
  transition:
    background-color 0.2s ease,
    border-color 0.2s ease,
    transform 0.2s ease;

  &:hover {
    background: rgba(255, 255, 255, 0.17);
    border-color: rgba(255, 255, 255, 0.34);
    transform: translateY(-1px);
  }
}

.pill-dot {
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: var(--lg-pill-dot);
}

/* 建筑光影大字排印模式左侧舞台（纯排印无插画） */
.visual-stage.is-editorial-stage {
  max-width: 720px;
}

.ed-top-rule {
  width: 56px;
  height: 2px;
  background: var(--ed-rule);
  margin-bottom: 28px;
}

.ed-hero-title {
  margin: 0 0 22px;
  font-size: clamp(34px, 3.2vw, 56px);
  font-weight: 700;
  line-height: 1.18;
  letter-spacing: 0.02em;
  color: #ffffff;
  text-shadow: 0 8px 32px rgba(8, 16, 28, 0.35);
}

.ed-hero-desc {
  margin: 0 0 52px;
  font-size: clamp(14.5px, 1.05vw, 16.5px);
  line-height: 1.85;
  color: rgba(229, 236, 245, 0.84);
  max-width: 540px;
  letter-spacing: 0.02em;
}

.ed-pillars {
  width: 100%;
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 28px;
  padding-top: 26px;
  border-top: 1px solid rgba(255, 255, 255, 0.24);
}

.ed-pillar-title {
  font-size: 15px;
  font-weight: 700;
  color: #ffffff;
  margin-bottom: 8px;
  letter-spacing: 0.04em;
}

.ed-pillar-desc {
  font-size: 13.5px;
  line-height: 1.65;
  color: rgba(214, 224, 236, 0.76);
}

/* 底部极简页脚 */
.login-footer {
  position: relative;
  z-index: 2;
  width: 100%;
  padding: 0 var(--edge-px) 20px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 12.5px;
  color: var(--lg-footer-color);
  letter-spacing: 0.03em;
}

@keyframes stageIn {
  from {
    opacity: 0;
    transform: translateY(16px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

/* 笔记本矮屏紧凑适配（1440×900 / 1280×720 / 1080p 125% 缩放） */
@media (max-height: 780px) {
  .login-main {
    padding-top: 8px;
    padding-bottom: 12px;
  }

  .hero-badge {
    margin-bottom: 10px;
  }

  .hero-title {
    margin-bottom: 8px;
    font-size: clamp(26px, 2.3vw, 36px);
  }

  .feature-pills {
    margin-top: 8px;
    gap: 8px;
  }

  .feature-pill {
    padding: 6px 12px;
    font-size: 12.5px;
  }

  .login-footer {
    padding-bottom: 14px;
  }
}

/* 1366×768 或 1080p 150% 缩放超矮屏紧凑适配（可视高度约 600~660px） */
@media (max-height: 660px) {
  .login-main {
    padding-top: 6px;
    padding-bottom: 8px;
  }

  .hero-badge {
    margin-bottom: 8px;
    padding: 4px 11px;
    font-size: 12px;
  }

  .hero-title {
    margin-bottom: 6px;
    font-size: clamp(24px, 2vw, 31px);
  }

  .hero-desc {
    font-size: 13.5px;
    line-height: 1.5;
  }

  .ed-top-rule {
    margin-bottom: 18px;
  }

  .ed-hero-title {
    margin-bottom: 14px;
    font-size: clamp(28px, 2.6vw, 40px);
  }

  .ed-hero-desc {
    margin-bottom: 28px;
    font-size: 14px;
    line-height: 1.65;
  }

  .ed-pillars {
    padding-top: 18px;
    gap: 18px;
  }

  .feature-pills {
    margin-top: 6px;
    gap: 7px;
  }

  .feature-pill {
    padding: 5px 11px;
    font-size: 12px;
  }

  .login-footer {
    padding-bottom: 10px;
  }
}

@media (max-width: 1120px) {
  .login-main {
    grid-template-columns: minmax(0, 1fr) 396px;
    gap: 28px;
  }
}

@media (max-width: 960px) {
  .login-main {
    grid-template-columns: 1fr;
    padding: 20px 20px;
    justify-items: center;
  }

  .visual-stage {
    display: none;
  }

  .login-footer {
    justify-content: center;
    padding-bottom: 16px;
  }

  .footer-right {
    display: none;
  }
}

@media (prefers-reduced-motion: reduce) {
  .visual-stage {
    animation: none !important;
  }
}
</style>
