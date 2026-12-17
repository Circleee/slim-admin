<script setup lang="ts">
import { useId } from 'vue'

withDefaults(
  defineProps<{
    /** 显示尺寸（px） */
    size?: number
    /** solid：主色渐变底+纯白立体图标（用于侧边栏/顶栏）；light：通透白底+主题色图标（用于深色登录页） */
    variant?: 'solid' | 'light'
    /** light 模式下可选传入外部主题色 */
    primaryColor?: string
    accentColor?: string
    deepColor?: string
  }>(),
  {
    size: 36,
    variant: 'solid',
    primaryColor: '',
    accentColor: '',
    deepColor: ''
  }
)

const uid = useId()
</script>

<template>
  <span
    class="slim-brand-mark"
    :class="`is-${variant}`"
    :style="{
      width: `${size}px`,
      height: `${size}px`,
      '--mark-primary': primaryColor || 'var(--slim-primary, #2563eb)',
      '--mark-accent': accentColor || 'color-mix(in srgb, var(--slim-primary, #2563eb) 52%, #ffffff)',
      '--mark-deep': deepColor || 'color-mix(in srgb, var(--slim-primary, #2563eb) 68%, #0f172a)'
    }"
    aria-hidden="true"
  >
    <svg viewBox="0 0 40 40" fill="none" xmlns="http://www.w3.org/2000/svg">
      <defs>
        <!-- Solid 徽章背景与高光渐变 -->
        <linearGradient :id="`${uid}-solid-bg`" x1="2" y1="2" x2="38" y2="39" gradientUnits="userSpaceOnUse">
          <stop offset="0%" class="stop-solid-start" />
          <stop offset="52%" class="stop-solid-mid" />
          <stop offset="100%" class="stop-solid-end" />
        </linearGradient>
        <radialGradient
          :id="`${uid}-solid-glow`"
          cx="0"
          cy="0"
          r="1"
          gradientUnits="userSpaceOnUse"
          gradientTransform="translate(10 6) rotate(48) scale(28)"
        >
          <stop offset="0%" stop-color="#ffffff" stop-opacity="0.34" />
          <stop offset="100%" stop-color="#ffffff" stop-opacity="0" />
        </radialGradient>
        <linearGradient :id="`${uid}-rim`" x1="4" y1="2" x2="36" y2="38" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stop-color="#ffffff" stop-opacity="0.52" />
          <stop offset="55%" stop-color="#ffffff" stop-opacity="0.14" />
          <stop offset="100%" stop-color="#ffffff" stop-opacity="0.04" />
        </linearGradient>

        <!-- Light 徽章通透白底渐变 -->
        <linearGradient :id="`${uid}-light-bg`" x1="0" y1="0" x2="40" y2="40" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stop-color="#ffffff" />
          <stop offset="100%" stop-color="#f1f5f9" />
        </linearGradient>

        <!-- S 棱镜上下双翼渐变 -->
        <linearGradient
          :id="`${uid}-glyph-top`"
          x1="10"
          y1="9.6"
          x2="30"
          y2="22.5"
          gradientUnits="userSpaceOnUse"
        >
          <stop offset="0%" class="stop-glyph-start" />
          <stop offset="100%" class="stop-glyph-end" />
        </linearGradient>
        <linearGradient
          :id="`${uid}-glyph-bottom`"
          x1="30"
          y1="30.4"
          x2="10"
          y2="17.5"
          gradientUnits="userSpaceOnUse"
        >
          <stop offset="0%" class="stop-spine-start" />
          <stop offset="100%" class="stop-spine-end" />
        </linearGradient>
      </defs>

      <!-- 外层精工圆角方盾底板 -->
      <rect
        x="0.5"
        y="0.5"
        width="39"
        height="39"
        rx="10.5"
        :fill="variant === 'solid' ? `url(#${uid}-solid-bg)` : `url(#${uid}-light-bg)`"
      />

      <!-- 顶角柔光与极细精密网格纹理 -->
      <rect
        v-if="variant === 'solid'"
        x="0.5"
        y="0.5"
        width="39"
        height="39"
        rx="10.5"
        :fill="`url(#${uid}-solid-glow)`"
      />
      <path
        d="M25 39 L39 25 M31 39 L39 31"
        :stroke="variant === 'solid' ? '#ffffff' : 'var(--mark-primary)'"
        :stroke-opacity="variant === 'solid' ? '0.14' : '0.1'"
        stroke-width="1"
        stroke-linecap="round"
      />

      <!-- 精密内描边高光框 -->
      <rect
        x="1"
        y="1"
        width="38"
        height="38"
        rx="10"
        fill="none"
        :stroke="variant === 'solid' ? `url(#${uid}-rim)` : 'rgba(255, 255, 255, 0.92)'"
        stroke-width="1"
      />

      <!-- SlimAdmin 专属几何叠层 S 动势棱镜标志 -->
      <g class="mark-glyph">
        <!-- 1. 上半精工棱镜翼（S 上横 + 左脊 + 中部左楔，中心斜切分离） -->
        <g class="mark-wing-top">
          <path
            d="M12.2 9.6 H28.9 C29.9 9.6 30.4 10.7 29.8 11.48 L27.85 14.05 C27.5 14.5 26.95 14.75 26.35 14.75 H15.1 V17.55 H20.15 L17.35 22.45 H12.2 C10.98 22.45 10.0 21.47 10.0 20.25 V11.8 C10.0 10.58 10.98 9.6 12.2 9.6 Z"
            :fill="`url(#${uid}-glyph-top)`"
          />
          <path
            d="M10.0 14.75 H15.1 L10.0 18.35 Z"
            :fill="variant === 'solid' ? '#0f172a' : 'var(--mark-deep)'"
            :fill-opacity="variant === 'solid' ? '0.18' : '0.2'"
          />
        </g>

        <!-- 2. 下半对称棱镜翼（S 中部右楔 + 右脊 + 下横，180° 中心对称） -->
        <g class="mark-wing-bottom">
          <path
            d="M27.8 30.4 H11.1 C10.1 30.4 9.6 29.3 10.2 28.52 L12.15 25.95 C12.5 25.5 13.05 25.25 13.65 25.25 H24.9 V22.45 H19.85 L22.65 17.55 H27.8 C29.02 17.55 30.0 18.53 30.0 19.75 V28.2 C30.0 29.42 29.02 30.4 27.8 30.4 Z"
            :fill="`url(#${uid}-glyph-bottom)`"
          />
          <path
            d="M30.0 25.25 H24.9 L30.0 21.65 Z"
            :fill="variant === 'solid' ? '#0f172a' : 'var(--mark-deep)'"
            :fill-opacity="variant === 'solid' ? '0.18' : '0.2'"
          />
        </g>
      </g>
    </svg>
  </span>
</template>

<style lang="scss" scoped>
.slim-brand-mark {
  @include flex-center($inline: true);
  flex-shrink: 0;
  border-radius: 10.5px;

  @include motion-ok {
    transition:
      transform 0.22s cubic-bezier(0.22, 1, 0.36, 1),
      filter 0.22s ease;
  }

  svg {
    width: 100%;
    height: 100%;
    display: block;
  }

  // Solid 模式（侧边栏 / 顶栏 / 通用登录页）：主题渐变底 + 纯白精工立体徽标
  &.is-solid {
    filter: drop-shadow(0 5px 12px color-mix(in oklab, var(--mark-primary) 34%, transparent));

    .stop-solid-start {
      stop-color: color-mix(in oklab, var(--mark-primary) 76%, #ffffff);
    }

    .stop-solid-mid {
      stop-color: var(--mark-primary);
    }

    .stop-solid-end {
      stop-color: var(--mark-deep);
    }

    .stop-glyph-start {
      stop-color: #ffffff;
    }

    .stop-glyph-end {
      stop-color: #ffffff;
      stop-opacity: 0.92;
    }

    .stop-spine-start {
      stop-color: #ffffff;
      stop-opacity: 0.94;
    }

    .stop-spine-end {
      stop-color: color-mix(in oklab, var(--mark-primary) 22%, #ffffff);
      stop-opacity: 0.84;
    }
  }

  // Light 模式：通透白底 + 主题色立体棱镜徽标
  &.is-light {
    filter: drop-shadow(0 10px 22px rgba(10, 25, 78, 0.24));

    .stop-glyph-start {
      stop-color: var(--mark-accent);
    }

    .stop-glyph-end,
    .stop-spine-start {
      stop-color: var(--mark-primary);
    }

    .stop-spine-end {
      stop-color: var(--mark-deep);
    }
  }
}

@include motion-ok {
  .mark-wing-top,
  .mark-wing-bottom {
    transition: transform 0.22s cubic-bezier(0.22, 1, 0.36, 1);
  }

  @each $host in ('.sidebar-brand', '.top-brand', '.brand-logo') {
    :global(#{$host}:hover .slim-brand-mark) {
      transform: translateY(-0.5px) scale(1.03);
    }

    :global(#{$host}:hover .slim-brand-mark .mark-wing-top) {
      transform: translate(0.7px, -0.4px);
    }

    :global(#{$host}:hover .slim-brand-mark .mark-wing-bottom) {
      transform: translate(-0.7px, 0.4px);
    }
  }
}
</style>
