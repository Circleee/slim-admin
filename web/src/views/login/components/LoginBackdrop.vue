<script setup lang="ts">
import { ref } from 'vue'
import type { LoginThemePalette } from '../loginTheme'

defineProps<{
  palette: LoginThemePalette
  paused?: boolean
}>()

const cube1Ref = ref<HTMLElement | null>(null)
const cube2Ref = ref<HTMLElement | null>(null)
const cube3Ref = ref<HTMLElement | null>(null)
const cube4Ref = ref<HTMLElement | null>(null)

function setParallax(x: number, y: number) {
  if (cube1Ref.value) {
    cube1Ref.value.style.transform = `translate3d(${(x * -14).toFixed(2)}px, ${(y * -10).toFixed(2)}px, 0)`
  }
  if (cube2Ref.value) {
    cube2Ref.value.style.transform = `translate3d(${(x * -10).toFixed(2)}px, ${(y * -8).toFixed(2)}px, 0)`
  }
  if (cube3Ref.value) {
    cube3Ref.value.style.transform = `translate3d(${(x * 12).toFixed(2)}px, ${(y * 8).toFixed(2)}px, 0)`
  }
  if (cube4Ref.value) {
    cube4Ref.value.style.transform = `translate3d(${(x * 10).toFixed(2)}px, ${(y * -8).toFixed(2)}px, 0)`
  }
}

defineExpose({ setParallax })
</script>

<template>
  <div class="login-backdrop" :class="{ 'is-paused': paused }" aria-hidden="true">
    <!-- 纯径向渐变氛围光晕（替代大半径 filter: blur，大幅降低 GPU 合成开销） -->
    <div class="bg-layer bg-glow glow-top" />
    <div class="bg-layer bg-glow glow-stage" />
    <div class="bg-layer bg-glow glow-bottom" />
    <div class="bg-layer bg-aurora" />

    <!-- 全幅 30° 等距微网格 -->
    <svg class="bg-layer bg-iso-grid">
      <defs>
        <pattern id="isoGridPattern" width="69.282" height="40" patternUnits="userSpaceOnUse">
          <path
            d="M34.641 0 L69.282 20 L34.641 40 L0 20 Z"
            fill="none"
            :stroke="palette.gridStroke"
            stroke-width="0.9"
          />
        </pattern>
      </defs>
      <rect width="100%" height="100%" fill="url(#isoGridPattern)" />
    </svg>

    <!-- 四角平衡分布的水晶等距悬浮立方体 -->
    <div ref="cube1Ref" class="cube-layer cube-1">
      <svg viewBox="0 0 72 82" fill="none">
        <defs>
          <linearGradient id="c1Top" x1="12" y1="8" x2="60" y2="34" gradientUnits="userSpaceOnUse">
            <stop offset="0%" :stop-color="palette.cube1.topStart" stop-opacity="0.95" />
            <stop offset="100%" :stop-color="palette.cube1.topEnd" stop-opacity="0.85" />
          </linearGradient>
          <linearGradient id="c1Left" x1="8" y1="22" x2="36" y2="76" gradientUnits="userSpaceOnUse">
            <stop offset="0%" :stop-color="palette.cube1.leftStart" stop-opacity="0.82" />
            <stop offset="100%" :stop-color="palette.cube1.leftEnd" stop-opacity="0.9" />
          </linearGradient>
          <linearGradient id="c1Right" x1="64" y1="22" x2="36" y2="76" gradientUnits="userSpaceOnUse">
            <stop offset="0%" :stop-color="palette.cube1.rightStart" stop-opacity="0.9" />
            <stop offset="100%" :stop-color="palette.cube1.rightEnd" stop-opacity="0.95" />
          </linearGradient>
        </defs>
        <polygon points="36,4 66,21.3 36,38.6 6,21.3" fill="url(#c1Top)" />
        <polygon points="6,21.3 36,38.6 36,73.2 6,55.9" fill="url(#c1Left)" />
        <polygon points="66,21.3 36,38.6 36,73.2 66,55.9" fill="url(#c1Right)" />
        <polyline
          points="6,21.3 36,4 66,21.3 36,38.6 6,21.3"
          :stroke="palette.cube1.edge"
          stroke-opacity="0.65"
          stroke-width="1"
          fill="none"
        />
        <line
          x1="36"
          y1="38.6"
          x2="36"
          y2="73.2"
          :stroke="palette.cube1.spine"
          stroke-opacity="0.55"
          stroke-width="1"
        />
      </svg>
    </div>

    <div ref="cube2Ref" class="cube-layer cube-2">
      <svg viewBox="0 0 72 82" fill="none">
        <defs>
          <linearGradient id="c2Top" x1="10" y1="6" x2="62" y2="36" gradientUnits="userSpaceOnUse">
            <stop offset="0%" :stop-color="palette.cube2.topStart" stop-opacity="0.92" />
            <stop offset="100%" :stop-color="palette.cube2.topEnd" stop-opacity="0.8" />
          </linearGradient>
          <linearGradient id="c2Left" x1="8" y1="24" x2="36" y2="76" gradientUnits="userSpaceOnUse">
            <stop offset="0%" :stop-color="palette.cube2.leftStart" stop-opacity="0.8" />
            <stop offset="100%" :stop-color="palette.cube2.leftEnd" stop-opacity="0.9" />
          </linearGradient>
          <linearGradient id="c2Right" x1="64" y1="24" x2="36" y2="76" gradientUnits="userSpaceOnUse">
            <stop offset="0%" :stop-color="palette.cube2.rightStart" stop-opacity="0.88" />
            <stop offset="100%" :stop-color="palette.cube2.rightEnd" stop-opacity="0.94" />
          </linearGradient>
        </defs>
        <polygon points="36,4 66,21.3 36,38.6 6,21.3" fill="url(#c2Top)" />
        <polygon points="6,21.3 36,38.6 36,73.2 6,55.9" fill="url(#c2Left)" />
        <polygon points="66,21.3 36,38.6 36,73.2 66,55.9" fill="url(#c2Right)" />
        <polyline
          points="6,21.3 36,4 66,21.3 36,38.6 6,21.3"
          :stroke="palette.cube2.edge"
          stroke-opacity="0.65"
          stroke-width="1"
          fill="none"
        />
        <line
          x1="36"
          y1="38.6"
          x2="36"
          y2="73.2"
          :stroke="palette.cube2.spine"
          stroke-opacity="0.5"
          stroke-width="1"
        />
      </svg>
    </div>

    <div ref="cube3Ref" class="cube-layer cube-3">
      <svg viewBox="0 0 72 82" fill="none">
        <polygon points="36,4 66,21.3 36,38.6 6,21.3" :fill="palette.cube3.top" fill-opacity="0.3" />
        <polygon points="6,21.3 36,38.6 36,73.2 6,55.9" :fill="palette.cube3.left" fill-opacity="0.2" />
        <polygon points="66,21.3 36,38.6 36,73.2 66,55.9" :fill="palette.cube3.right" fill-opacity="0.26" />
        <polygon
          points="36,4 66,21.3 66,55.9 36,73.2 6,55.9 6,21.3"
          stroke="#ffffff"
          stroke-opacity="0.52"
          stroke-width="1.1"
          fill="none"
        />
        <polyline
          points="6,21.3 36,38.6 66,21.3"
          stroke="#ffffff"
          stroke-opacity="0.48"
          stroke-width="1"
          fill="none"
        />
        <line x1="36" y1="38.6" x2="36" y2="73.2" stroke="#ffffff" stroke-opacity="0.38" stroke-width="1" />
      </svg>
    </div>

    <div ref="cube4Ref" class="cube-layer cube-4">
      <svg viewBox="0 0 72 82" fill="none">
        <polygon points="36,4 66,21.3 36,38.6 6,21.3" :fill="palette.cube4.top" fill-opacity="0.26" />
        <polygon points="6,21.3 36,38.6 36,73.2 6,55.9" :fill="palette.cube4.left" fill-opacity="0.18" />
        <polygon points="66,21.3 36,38.6 36,73.2 66,55.9" :fill="palette.cube4.right" fill-opacity="0.24" />
        <polygon
          points="36,4 66,21.3 66,55.9 36,73.2 6,55.9 6,21.3"
          stroke="#ffffff"
          stroke-opacity="0.42"
          stroke-width="1.1"
          fill="none"
        />
      </svg>
    </div>
  </div>
</template>

<style lang="scss" scoped>
.login-backdrop {
  position: absolute;
  inset: 0;
  overflow: hidden;
  pointer-events: none;
  z-index: 0;
}

.bg-layer {
  position: absolute;
  pointer-events: none;
}

.bg-glow {
  border-radius: 50%;
  will-change: transform;
}

.glow-top {
  width: 860px;
  height: 860px;
  top: -320px;
  left: -220px;
  background: radial-gradient(
    circle at center,
    var(--lg-glow-top) 0%,
    var(--lg-glow-top-mid) 40%,
    transparent 70%
  );
  animation: pulseGlow 12s ease-in-out infinite alternate;
}

.glow-stage {
  width: 840px;
  height: 620px;
  top: 16%;
  left: 6%;
  background: radial-gradient(
    ellipse at center,
    var(--lg-glow-stage) 0%,
    var(--lg-glow-stage-mid) 42%,
    transparent 72%
  );
  animation: pulseGlow 10s ease-in-out 1.5s infinite alternate;
}

.glow-bottom {
  width: 920px;
  height: 920px;
  right: -260px;
  bottom: -340px;
  background: radial-gradient(
    circle at center,
    var(--lg-glow-bottom) 0%,
    var(--lg-glow-bottom-mid) 42%,
    transparent 70%
  );
  animation: pulseGlow 14s ease-in-out infinite alternate-reverse;
}

.bg-aurora {
  inset: -10% -5%;
  background: linear-gradient(
    115deg,
    transparent 20%,
    rgba(255, 255, 255, 0.045) 42%,
    var(--lg-aurora-mid) 52%,
    transparent 72%
  );
  transform: rotate(-7deg);
}

.bg-iso-grid {
  inset: 0;
  width: 100%;
  height: 100%;
  mask-image: radial-gradient(ellipse 88% 82% at 46% 52%, rgba(0, 0, 0, 0.85), transparent 86%);
  -webkit-mask-image: radial-gradient(ellipse 88% 82% at 46% 52%, rgba(0, 0, 0, 0.85), transparent 86%);
}

/* 四角分布的漂浮水晶立方体 */
.cube-layer {
  position: absolute;
  pointer-events: none;
  z-index: 1;
  filter: drop-shadow(0 16px 24px var(--lg-cube-shadow));
  will-change: transform;
}

.cube-layer svg {
  display: block;
  width: 100%;
  height: auto;
}

.cube-1 {
  width: 56px;
  left: 3.5%;
  bottom: 10%;
}

.cube-1 svg {
  animation: floatSlow 6.8s ease-in-out infinite;
}

.cube-2 {
  width: 46px;
  left: 52%;
  bottom: 8%;
}

.cube-2 svg {
  animation: floatSlow 8.2s ease-in-out 1.1s infinite reverse;
}

.cube-3 {
  width: 40px;
  left: 58%;
  top: 12%;
}

.cube-3 svg {
  animation: floatSlow 6s ease-in-out 0.6s infinite;
}

.cube-4 {
  width: 34px;
  right: 3.5%;
  top: 15%;
}

.cube-4 svg {
  animation: floatSlow 7.4s ease-in-out 1.6s infinite;
}

/* 标签页不可见时冻结全部背景动效，避免后台空耗 GPU */
.login-backdrop.is-paused *,
.login-backdrop.is-paused {
  animation-play-state: paused !important;
}

@keyframes floatSlow {
  0%,
  100% {
    transform: translateY(0px) rotate(0deg);
  }
  50% {
    transform: translateY(-13px) rotate(2.5deg);
  }
}

@keyframes pulseGlow {
  0% {
    transform: scale(1) translate3d(0, 0, 0);
  }
  100% {
    transform: scale(1.06) translate3d(16px, -12px, 0);
  }
}

@media (max-width: 960px), (max-height: 640px) {
  .cube-layer {
    display: none;
  }
}

@media (prefers-reduced-motion: reduce) {
  .bg-glow,
  .cube-layer svg {
    animation: none !important;
  }
}
</style>
