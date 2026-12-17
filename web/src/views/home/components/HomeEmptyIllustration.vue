<script setup lang="ts">
export type HomeEmptyKind = 'todo-clear' | 'started-empty' | 'notice-empty' | 'activity-empty'

withDefaults(
  defineProps<{
    kind: HomeEmptyKind
    size?: number
  }>(),
  {
    size: 88
  }
)
</script>

<template>
  <div class="home-empty-svg" :style="{ width: `${size}px`, height: `${size}px` }" aria-hidden="true">
    <!-- 1. 待办已清零：悬浮日历/任务夹 + 绿色打勾描边入场 -->
    <svg v-if="kind === 'todo-clear'" viewBox="0 0 88 88" fill="none">
      <circle cx="44" cy="43" r="32" class="fill-soft" />
      <path d="M16 40 A30 30 0 0 1 64 20" class="stroke-border" stroke-dasharray="3 4" />
      <ellipse cx="44" cy="74" rx="22" ry="4" class="fill-shadow shadow-breath" />

      <g class="float-gentle">
        <!-- 日历/文件夹主体（先填充后描边，保证外轮廓利落清晰） -->
        <rect x="21" y="21" width="44" height="44" rx="9" class="fill-surface" />
        <path d="M21 30 A9 9 0 0 1 30 21 H56 A9 9 0 0 1 65 30 V33 H21 Z" class="fill-soft" />
        <line x1="21" y1="33" x2="65" y2="33" class="stroke-border" />
        <rect x="21" y="21" width="44" height="44" rx="9" fill="none" class="stroke-primary" />
        <!-- 顶部装订环 -->
        <line x1="33" y1="16" x2="33" y2="24" class="stroke-primary" />
        <line x1="53" y1="16" x2="53" y2="24" class="stroke-primary" />
        <!-- 已完成条目线 -->
        <rect x="29" y="40" width="6" height="6" rx="1.5" class="fill-soft stroke-primary-thin" />
        <line x1="39" y1="43" x2="55" y2="43" class="stroke-border-strong" />
        <rect x="29" y="51" width="6" height="6" rx="1.5" class="fill-soft stroke-primary-thin" />
        <line x1="39" y1="54" x2="49" y2="54" class="stroke-border" />

        <!-- 右下角成功徽章 + 描边入场对勾 -->
        <circle cx="62" cy="59" r="14" class="fill-success-soft" />
        <circle cx="62" cy="59" r="11" class="fill-success" />
        <path
          class="check-stroke"
          d="M57 59.2 L60.4 62.6 L67.2 55.6"
          stroke="#ffffff"
          stroke-width="2.1"
          stroke-linecap="round"
          stroke-linejoin="round"
        />
      </g>

      <!-- 轻盈星光点缀 -->
      <path
        d="M16 24 L17.3 26.7 L20 28 L17.3 29.3 L16 32 L14.7 29.3 L12 28 L14.7 26.7 Z"
        class="fill-primary twinkle-a"
      />
      <circle cx="72" cy="28" r="2.2" class="fill-success twinkle-b" />
    </svg>

    <!-- 2. 尚未发起申请：单据与纸飞机起航轨迹 -->
    <svg v-else-if="kind === 'started-empty'" viewBox="0 0 88 88" fill="none">
      <circle cx="44" cy="44" r="32" class="fill-soft" />
      <ellipse cx="42" cy="74" rx="20" ry="3.8" class="fill-shadow shadow-breath" />

      <!-- 轻盈起航虚线轨 -->
      <path class="trail-draw stroke-primary-muted" d="M22 61 C 28 53, 35 49, 44 45" stroke-dasharray="3 4" />

      <!-- 底层单据卡片 -->
      <rect x="20" y="34" width="32" height="34" rx="7" class="fill-surface stroke-border-strong" />
      <line x1="27" y1="45" x2="45" y2="45" class="stroke-border-strong" />
      <line x1="27" y1="52" x2="41" y2="52" class="stroke-border" />
      <line x1="27" y1="59" x2="36" y2="59" class="stroke-border" />

      <!-- 悬浮纸飞机 -->
      <g class="float-gentle">
        <path d="M42 35 L70 22 L59 50 L51 41 Z" class="fill-surface" />
        <path d="M42 35 L70 22 L51 41 Z" class="fill-soft" />
        <path d="M42 35 L70 22 L59 50 L51 41 Z" fill="none" class="stroke-primary" />
        <line x1="51" y1="41" x2="70" y2="22" class="stroke-primary" />
        <path d="M51 41 V49 L55.5 45" class="stroke-primary" />
      </g>

      <circle cx="24" cy="24" r="2.4" class="fill-primary twinkle-a" />
      <circle cx="69" cy="59" r="2" class="fill-border-strong twinkle-b" />
    </svg>

    <!-- 3. 暂无通知公告：极简悬浮双色信封 -->
    <svg v-else-if="kind === 'notice-empty'" viewBox="0 0 88 88" fill="none">
      <circle cx="44" cy="44" r="32" class="fill-soft" />
      <ellipse cx="44" cy="74" rx="22" ry="3.8" class="fill-shadow shadow-breath" />

      <g class="float-gentle">
        <!-- 探出信纸 -->
        <rect x="27" y="21" width="34" height="26" rx="5" class="fill-surface stroke-border-strong" />
        <line x1="34" y1="29" x2="54" y2="29" class="stroke-primary-muted" />
        <line x1="34" y1="35" x2="48" y2="35" class="stroke-border" />

        <!-- 信封主体（先填充后描边，消除圆角锯齿缝隙） -->
        <rect x="19" y="34" width="50" height="32" rx="8" class="fill-surface" />
        <path d="M19 39 L44 53 L69 39 V58 A8 8 0 0 1 61 66 H27 A8 8 0 0 1 19 58 Z" class="fill-soft" />
        <line x1="22" y1="63" x2="36" y2="49" class="stroke-border" />
        <line x1="66" y1="63" x2="52" y2="49" class="stroke-border" />
        <path d="M21 37.5 L44 52 L67 37.5" fill="none" class="stroke-primary" />
        <rect x="19" y="34" width="50" height="32" rx="8" fill="none" class="stroke-primary" />
        <!-- 封口小圆点 -->
        <circle cx="44" cy="51.5" r="2.8" class="fill-surface stroke-primary-thin" />
      </g>

      <!-- 右上星光与微粒 -->
      <path
        d="M68 20 L69.2 22.8 L72 24 L69.2 25.2 L68 28 L66.8 25.2 L64 24 L66.8 22.8 Z"
        class="fill-primary twinkle-a"
      />
      <circle cx="20" cy="25" r="2.2" class="fill-border-strong twinkle-b" />
    </svg>

    <!-- 4. 暂无最近动态：星光轨道与静谧脉冲核心 -->
    <svg v-else viewBox="0 0 88 88" fill="none">
      <circle cx="44" cy="44" r="32" class="fill-soft" />

      <!-- 双层倾斜星光轨道 -->
      <ellipse cx="44" cy="44" rx="30" ry="13" transform="rotate(-24 44 44)" class="stroke-border-strong" />
      <ellipse
        cx="44"
        cy="44"
        rx="28"
        ry="12"
        transform="rotate(28 44 44)"
        class="stroke-primary-muted orbit-dash"
        stroke-dasharray="5 6"
      />

      <!-- 中心静谧脉冲核 -->
      <g class="float-gentle">
        <circle cx="44" cy="44" r="14" class="fill-surface stroke-primary" />
        <circle cx="44" cy="44" r="8" class="fill-soft" />
        <path d="M37 44 H41 L43 39.5 L45.5 48.5 L47.5 44 H51" class="stroke-primary" />
      </g>

      <!-- 轨道星点与四角星芒 -->
      <circle cx="67" cy="33" r="3.2" class="fill-surface stroke-primary-thin twinkle-a" />
      <circle cx="21" cy="55" r="2.6" class="fill-primary twinkle-b" />
      <path
        d="M63 60 L64.3 62.7 L67 64 L64.3 65.3 L63 68 L61.7 65.3 L59 64 L61.7 62.7 Z"
        class="fill-primary twinkle-a"
      />
      <path
        d="M24 22 L25 24 L27 25 L25 26 L24 28 L23 26 L21 25 L23 24 Z"
        class="fill-border-strong twinkle-b"
      />
    </svg>
  </div>
</template>

<style lang="scss" scoped>
.home-empty-svg {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.home-empty-svg svg {
  width: 100%;
  height: 100%;
  display: block;
  overflow: visible;
}

/* 统一线性双色语义 Token（自动适配 4 套视觉风格与自定义主色） */
.fill-surface {
  fill: var(--slim-bg-surface);
}
.fill-soft {
  fill: var(--slim-primary-soft);
}
.fill-primary {
  fill: var(--slim-primary);
}
.fill-success {
  fill: var(--slim-success);
}
.fill-success-soft {
  fill: var(--slim-success-soft);
}
.fill-border-strong {
  fill: var(--slim-border-strong);
}
.fill-shadow {
  fill: var(--slim-border);
  opacity: 0.72;
}

.stroke-primary {
  stroke: var(--slim-primary);
  stroke-width: 1.65;
  stroke-linecap: round;
  stroke-linejoin: round;
}
.stroke-primary-thin {
  stroke: var(--slim-primary);
  stroke-width: 1.35;
  stroke-linecap: round;
  stroke-linejoin: round;
}
.stroke-primary-muted {
  stroke: var(--slim-primary);
  stroke-opacity: 0.45;
  stroke-width: 1.5;
  stroke-linecap: round;
  stroke-linejoin: round;
}
.stroke-border {
  stroke: var(--slim-border);
  stroke-width: 1.5;
  stroke-linecap: round;
  stroke-linejoin: round;
}
.stroke-border-strong {
  stroke: var(--slim-border-strong);
  stroke-width: 1.5;
  stroke-linecap: round;
  stroke-linejoin: round;
}

/* 克制的微动效 */
.float-gentle {
  animation: emptyFloat 4.8s ease-in-out infinite;
}

.shadow-breath {
  transform-box: fill-box;
  transform-origin: center;
  animation: shadowBreath 4.8s ease-in-out infinite;
}

.check-stroke {
  stroke-dasharray: 22;
  stroke-dashoffset: 22;
  animation: checkDraw 0.55s cubic-bezier(0.22, 1, 0.36, 1) 0.16s forwards;
}

.trail-draw {
  stroke-dashoffset: 24;
  animation: trailFlow 3.4s linear infinite;
}

.orbit-dash {
  animation: orbitFlow 7s linear infinite;
}

.twinkle-a {
  animation: starTwinkle 3.2s ease-in-out infinite;
}

.twinkle-b {
  animation: starTwinkle 3.8s ease-in-out 1.1s infinite;
}

@keyframes emptyFloat {
  0%,
  100% {
    transform: translateY(0px);
  }
  50% {
    transform: translateY(-3.5px);
  }
}

@keyframes shadowBreath {
  0%,
  100% {
    transform: scaleX(1);
    opacity: 0.72;
  }
  50% {
    transform: scaleX(0.9);
    opacity: 0.48;
  }
}

@keyframes checkDraw {
  to {
    stroke-dashoffset: 0;
  }
}

@keyframes trailFlow {
  to {
    stroke-dashoffset: 0;
  }
}

@keyframes orbitFlow {
  to {
    stroke-dashoffset: -44;
  }
}

@keyframes starTwinkle {
  0%,
  100% {
    opacity: 0.38;
  }
  50% {
    opacity: 0.95;
  }
}

@media (prefers-reduced-motion: reduce) {
  .float-gentle,
  .shadow-breath,
  .trail-draw,
  .orbit-dash,
  .twinkle-a,
  .twinkle-b {
    animation: none !important;
  }

  .check-stroke {
    animation: none !important;
    stroke-dashoffset: 0;
  }
}
</style>
