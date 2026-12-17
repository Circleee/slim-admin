<script setup lang="ts">
import { routeProgressState } from '@/utils/routeProgress'
</script>

<template>
  <div
    class="slim-route-progress"
    :class="{
      'is-visible': routeProgressState.visible,
      'is-failed': routeProgressState.failed
    }"
    aria-hidden="true"
  >
    <div
      class="slim-route-progress-bar"
      :style="{ transform: `scaleX(${routeProgressState.percent / 100})` }"
    />
  </div>
</template>

<style lang="scss" scoped>
.slim-route-progress {
  position: fixed;
  top: 0;
  left: 0;
  right: 0;
  height: 2.5px;
  z-index: 9999;
  pointer-events: none;
  opacity: 0;
  transition: opacity 0.22s cubic-bezier(0.22, 1, 0.36, 1);

  &.is-visible {
    opacity: 1;
  }

  &.is-failed .slim-route-progress-bar {
    background: linear-gradient(
      90deg,
      color-mix(in oklab, var(--slim-danger) 55%, transparent) 0%,
      var(--slim-danger) 75%,
      color-mix(in oklab, var(--slim-danger) 55%, #ffffff) 100%
    );
    box-shadow:
      0 0 10px color-mix(in oklab, var(--slim-danger) 60%, transparent),
      0 1px 4px color-mix(in oklab, var(--slim-danger) 35%, transparent);
  }
}

.slim-route-progress-bar {
  position: relative;
  width: 100%;
  height: 100%;
  transform-origin: left center;
  border-radius: 0 99px 99px 0;
  background: linear-gradient(
    90deg,
    color-mix(in oklab, var(--slim-primary) 42%, transparent) 0%,
    var(--slim-primary) 68%,
    color-mix(in oklab, var(--slim-primary) 45%, #ffffff) 100%
  );
  box-shadow:
    0 0 12px color-mix(in oklab, var(--slim-primary) 58%, transparent),
    0 1px 4px color-mix(in oklab, var(--slim-primary) 34%, transparent);

  // 末端微光彗星头
  &::after {
    content: '';
    position: absolute;
    top: -1px;
    right: 0;
    width: 36px;
    height: 4.5px;
    border-radius: 99px;
    background: radial-gradient(
      ellipse at right center,
      rgba(255, 255, 255, 0.92) 0%,
      color-mix(in oklab, var(--slim-primary) 55%, transparent) 55%,
      transparent 100%
    );
    pointer-events: none;
  }

  @include motion-ok {
    transition: transform 0.22s cubic-bezier(0.22, 1, 0.36, 1);
  }
}
</style>
