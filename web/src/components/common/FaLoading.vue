<script setup lang="ts">
withDefaults(
  defineProps<{
    /** 加载提示文案 */
    text?: string
    /** 副标题（可选） */
    subtext?: string
    /** 尺寸档位 */
    size?: 'sm' | 'md' | 'lg'
    /** 是否以绝对定位遮罩层覆盖父容器 */
    overlay?: boolean
  }>(),
  {
    text: '加载中',
    subtext: '',
    size: 'md',
    overlay: false
  }
)
</script>

<template>
  <div
    class="fa-loading-host"
    :class="[`is-${size}`, { 'is-overlay': overlay }]"
    role="status"
    aria-live="polite"
  >
    <div v-if="overlay" class="fa-loading-scanline" aria-hidden="true" />
    <div class="fa-loading-capsule">
      <div class="fa-loading-orb" aria-hidden="true">
        <span class="fa-orb-outer" />
        <svg class="fa-orb-svg" viewBox="0 0 44 44" fill="none">
          <circle class="fa-orb-track" cx="22" cy="22" r="18" />
          <circle class="fa-orb-arc" cx="22" cy="22" r="18" />
        </svg>
        <span class="fa-orb-core" />
      </div>
      <div v-if="text || subtext" class="fa-loading-copy">
        <span v-if="text" class="fa-loading-label">{{ text }}</span>
        <span v-if="subtext" class="fa-loading-sub">{{ subtext }}</span>
      </div>
    </div>
  </div>
</template>

<style lang="scss" scoped>
.fa-loading-host {
  @include flex-center;
  --orb-size: 38px;
  position: relative;
  width: 100%;
  min-height: 120px;

  &.is-sm {
    --orb-size: 28px;
    min-height: 76px;
  }

  &.is-lg {
    --orb-size: 46px;
    min-height: 180px;
  }

  &.is-overlay {
    position: absolute;
    inset: 0;
    z-index: 4;
    min-height: 0;
    border-radius: inherit;
    overflow: hidden;
    background: color-mix(in oklab, var(--fa-bg-surface, #ffffff) 78%, transparent);
    backdrop-filter: blur(5px) saturate(125%);
    -webkit-backdrop-filter: blur(5px) saturate(125%);
  }
}

.fa-loading-scanline {
  position: absolute;
  top: 0;
  left: 0;
  width: 42%;
  height: 2px;
  border-radius: 99px;
  pointer-events: none;
  background: linear-gradient(
    90deg,
    transparent 0%,
    color-mix(in oklab, var(--fa-primary, #2563eb) 36%, transparent) 24%,
    var(--fa-primary, #2563eb) 58%,
    color-mix(in oklab, var(--fa-primary, #2563eb) 40%, #ffffff) 82%,
    transparent 100%
  );
  box-shadow: 0 0 10px color-mix(in oklab, var(--fa-primary, #2563eb) 48%, transparent);
  transform: translateX(-110%);

  @include motion-ok {
    animation: faHostScan 1.55s cubic-bezier(0.4, 0, 0.2, 1) infinite;
  }
}

.fa-loading-capsule {
  display: inline-flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  min-width: 118px;
  padding: 16px 24px 14px;
  border-radius: calc(var(--fa-radius-lg, 12px) + 2px);
  background: color-mix(in oklab, var(--fa-bg-surface, #ffffff) 94%, transparent);
  border: 1px solid color-mix(in oklab, var(--fa-primary, #2563eb) 16%, var(--fa-border, #e2e8f0));
  box-shadow:
    0 14px 32px -10px color-mix(in oklab, var(--fa-primary, #2563eb) 20%, rgba(15, 23, 42, 0.16)),
    0 2px 8px rgba(15, 23, 42, 0.05),
    inset 0 1px 0 rgba(255, 255, 255, 0.88);
  backdrop-filter: blur(12px);
  -webkit-backdrop-filter: blur(12px);

  @include motion-ok {
    animation: faCapsuleIn 0.24s cubic-bezier(0.22, 1, 0.36, 1) both;
  }
}

.fa-loading-orb {
  position: relative;
  width: var(--orb-size);
  height: var(--orb-size);
  display: flex;
  align-items: center;
  justify-content: center;
}

.fa-orb-outer {
  position: absolute;
  inset: -2px;
  border-radius: 50%;
  border: 1.5px solid color-mix(in oklab, var(--fa-primary, #2563eb) 12%, transparent);
  border-bottom-color: color-mix(in oklab, var(--fa-primary, #2563eb) 52%, transparent);

  @include motion-ok {
    animation: faOrbCounterSpin 2.3s linear infinite;
  }
}

.fa-orb-svg {
  width: 100%;
  height: 100%;
  display: block;
  filter: drop-shadow(0 0 5px color-mix(in oklab, var(--fa-primary, #2563eb) 36%, transparent));

  @include motion-ok {
    animation: faOrbSpin 1.35s linear infinite;
  }
}

.fa-orb-track {
  stroke: color-mix(in oklab, var(--fa-primary, #2563eb) 10%, transparent);
  stroke-width: 2.6;
}

.fa-orb-arc {
  stroke: var(--fa-primary, #2563eb);
  stroke-width: 2.8;
  stroke-linecap: round;
  stroke-dasharray: 44 120;
  stroke-dashoffset: 0;

  @include motion-ok {
    animation: faOrbDash 1.4s ease-in-out infinite;
  }
}

.fa-orb-core {
  position: absolute;
  width: 7px;
  height: 7px;
  border-radius: 2px;
  background: linear-gradient(
    135deg,
    color-mix(in oklab, var(--fa-primary, #2563eb) 55%, #ffffff),
    var(--fa-primary, #2563eb)
  );
  box-shadow: 0 0 10px color-mix(in oklab, var(--fa-primary, #2563eb) 55%, transparent);
  transform: rotate(45deg);

  @include motion-ok {
    animation: faCorePulse 1.6s ease-in-out infinite;
  }
}

.fa-loading-copy {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 2px;
  text-align: center;
}

.fa-loading-label {
  font-size: 13px;
  font-weight: 500;
  letter-spacing: 0.04em;
  color: var(--fa-text-secondary, #475569);
}

.fa-loading-sub {
  font-size: 11.5px;
  color: var(--fa-text-muted, #94a3b8);
}

@keyframes faHostScan {
  0% {
    transform: translateX(-110%);
  }
  100% {
    transform: translateX(340%);
  }
}

@keyframes faCapsuleIn {
  from {
    opacity: 0;
    transform: translateY(4px) scale(0.96);
  }
  to {
    opacity: 1;
    transform: translateY(0) scale(1);
  }
}

@keyframes faOrbSpin {
  to {
    transform: rotate(360deg);
  }
}

@keyframes faOrbCounterSpin {
  to {
    transform: rotate(-360deg);
  }
}

@keyframes faOrbDash {
  0% {
    stroke-dasharray: 12 120;
    stroke-dashoffset: 0;
  }
  50% {
    stroke-dasharray: 64 120;
    stroke-dashoffset: -28;
  }
  100% {
    stroke-dasharray: 12 120;
    stroke-dashoffset: -112;
  }
}

@keyframes faCorePulse {
  0%,
  100% {
    transform: rotate(45deg) scale(0.86);
    opacity: 0.78;
  }
  50% {
    transform: rotate(45deg) scale(1.12);
    opacity: 1;
  }
}
</style>
