<script setup lang="ts">
import { ref } from 'vue'
import type { LoginThemePalette } from '../loginTheme'

defineProps<{
  palette: LoginThemePalette
  paused?: boolean
}>()

const wrapRef = ref<HTMLElement | null>(null)

function setParallax(x: number, y: number) {
  if (wrapRef.value) {
    wrapRef.value.style.transform = `translate3d(${(x * 7).toFixed(2)}px, ${(y * 5).toFixed(2)}px, 0)`
  }
}

defineExpose({ setParallax })
</script>

<template>
  <div ref="wrapRef" class="iso-stage-wrap" :class="{ 'is-paused': paused }" aria-hidden="true">
    <svg class="iso-scene" viewBox="0 0 780 426" fill="none" xmlns="http://www.w3.org/2000/svg">
      <defs>
        <!-- 静态阴影与静态光束使用一次性栅格化模糊，避免动态节点每帧重算滤镜 -->
        <filter id="groundBlur" x="-25%" y="-25%" width="150%" height="150%">
          <feGaussianBlur stdDeviation="14" />
        </filter>
        <filter id="beamBlur" x="-35%" y="-25%" width="170%" height="150%">
          <feGaussianBlur stdDeviation="7" />
        </filter>

        <!-- 主底座与卫星底座渐变 -->
        <linearGradient id="baseTopGrad" x1="220" y1="188" x2="560" y2="384" gradientUnits="userSpaceOnUse">
          <stop offset="0%" :stop-color="palette.baseTopStart" />
          <stop offset="52%" :stop-color="palette.baseTopMid" />
          <stop offset="100%" :stop-color="palette.baseTopEnd" />
        </linearGradient>
        <linearGradient id="baseLeftGrad" x1="220" y1="286" x2="390" y2="410" gradientUnits="userSpaceOnUse">
          <stop offset="0%" :stop-color="palette.baseLeftStart" />
          <stop offset="100%" :stop-color="palette.baseLeftEnd" />
        </linearGradient>
        <linearGradient id="baseRightGrad" x1="390" y1="286" x2="560" y2="410" gradientUnits="userSpaceOnUse">
          <stop offset="0%" :stop-color="palette.baseRightStart" />
          <stop offset="100%" :stop-color="palette.baseRightEnd" />
        </linearGradient>

        <linearGradient id="satTopGrad" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0%" :stop-color="palette.satTopStart" stop-opacity="0.74" />
          <stop offset="100%" :stop-color="palette.satTopEnd" stop-opacity="0.88" />
        </linearGradient>
        <linearGradient id="satLeftGrad" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" :stop-color="palette.satLeftStart" stop-opacity="0.88" />
          <stop offset="100%" :stop-color="palette.satLeftEnd" stop-opacity="0.95" />
        </linearGradient>
        <linearGradient id="satRightGrad" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" :stop-color="palette.satRightStart" stop-opacity="0.9" />
          <stop offset="100%" :stop-color="palette.satRightEnd" stop-opacity="0.96" />
        </linearGradient>

        <linearGradient id="deckTopGrad" x1="-74" y1="-74" x2="74" y2="74" gradientUnits="userSpaceOnUse">
          <stop offset="0%" :stop-color="palette.deckTopStart" stop-opacity="0.46" />
          <stop offset="100%" :stop-color="palette.deckTopEnd" stop-opacity="0.2" />
        </linearGradient>

        <!-- 宽幅主玻璃大屏渐变 -->
        <linearGradient id="mainScreenBg" x1="0" y1="0" x2="252" y2="162" gradientUnits="userSpaceOnUse">
          <stop offset="0%" :stop-color="palette.screenBgStart" stop-opacity="0.97" />
          <stop offset="55%" :stop-color="palette.screenBgMid" stop-opacity="0.9" />
          <stop offset="100%" :stop-color="palette.screenBgEnd" stop-opacity="0.8" />
        </linearGradient>
        <linearGradient id="screenHeaderGrad" x1="0" y1="0" x2="252" y2="0" gradientUnits="userSpaceOnUse">
          <stop offset="0%" :stop-color="palette.screenHeaderStart" stop-opacity="0.94" />
          <stop offset="100%" :stop-color="palette.screenHeaderEnd" stop-opacity="0.88" />
        </linearGradient>
        <linearGradient id="chartAreaGrad" x1="0" y1="42" x2="0" y2="116" gradientUnits="userSpaceOnUse">
          <stop offset="0%" :stop-color="palette.chartAreaStart" stop-opacity="0.5" />
          <stop offset="65%" :stop-color="palette.chartAreaMid" stop-opacity="0.16" />
          <stop offset="100%" :stop-color="palette.chartAreaMid" stop-opacity="0" />
        </linearGradient>
        <linearGradient id="chartStrokeGrad" x1="16" y1="96" x2="156" y2="46" gradientUnits="userSpaceOnUse">
          <stop offset="0%" :stop-color="palette.chartStrokeStart" />
          <stop offset="55%" :stop-color="palette.chartStrokeMid" />
          <stop offset="100%" :stop-color="palette.chartStrokeEnd" />
        </linearGradient>
        <linearGradient id="sheenGrad" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0%" stop-color="#ffffff" stop-opacity="0" />
          <stop offset="50%" stop-color="#ffffff" stop-opacity="0.45" />
          <stop offset="100%" stop-color="#ffffff" stop-opacity="0" />
        </linearGradient>

        <!-- 右侧卫星全息光柱渐变 -->
        <linearGradient id="holoBeamGrad" x1="662" y1="134" x2="662" y2="284" gradientUnits="userSpaceOnUse">
          <stop offset="0%" :stop-color="palette.holoBeamMid" stop-opacity="0" />
          <stop offset="45%" :stop-color="palette.holoBeamMid" stop-opacity="0.28" />
          <stop offset="100%" :stop-color="palette.holoBeamEnd" stop-opacity="0.64" />
        </linearGradient>

        <!-- 悬浮玻璃卡片渐变 -->
        <linearGradient id="glassCardGrad" x1="0" y1="0" x2="124" y2="82" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stop-color="#ffffff" stop-opacity="0.95" />
          <stop offset="100%" :stop-color="palette.miniCardEnd" stop-opacity="0.76" />
        </linearGradient>
        <linearGradient id="shieldCardGrad" x1="0" y1="0" x2="90" y2="100" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stop-color="#ffffff" stop-opacity="0.3" />
          <stop offset="100%" :stop-color="palette.shieldCardEnd" stop-opacity="0.15" />
        </linearGradient>
        <linearGradient id="shieldFill" x1="45" y1="22" x2="45" y2="74" gradientUnits="userSpaceOnUse">
          <stop offset="0%" :stop-color="palette.shieldFillStart" />
          <stop offset="100%" :stop-color="palette.shieldFillEnd" />
        </linearGradient>

        <clipPath id="mainScreenClip">
          <rect x="0" y="0" width="252" height="162" rx="14" />
        </clipPath>
      </defs>

      <!-- 全幅宽屏地面环境阴影 -->
      <ellipse
        cx="390"
        cy="364"
        rx="236"
        ry="44"
        :fill="palette.groundShadow"
        opacity="0.46"
        filter="url(#groundBlur)"
      />
      <ellipse
        cx="118"
        cy="330"
        rx="84"
        ry="20"
        :fill="palette.groundShadow"
        opacity="0.34"
        filter="url(#groundBlur)"
      />
      <ellipse
        cx="662"
        cy="330"
        rx="84"
        ry="20"
        :fill="palette.groundShadow"
        opacity="0.34"
        filter="url(#groundBlur)"
      />

      <!-- 同心等距微光外环 -->
      <g transform="matrix(0.866, 0.5, -0.866, 0.5, 390, 298)" opacity="0.62">
        <rect
          x="-116"
          y="-116"
          width="232"
          height="232"
          rx="22"
          :stroke="palette.outerRingStroke"
          stroke-width="1.2"
          stroke-dasharray="6 7"
          fill="none"
          opacity="0.45"
        />
      </g>

      <!-- 宽幅左右互联光缆桥 -->
      <g class="bridge-tracks">
        <path
          d="M186 286 L228 286"
          :stroke="palette.bridgeBase"
          stroke-opacity="0.32"
          stroke-width="3"
          stroke-linecap="round"
        />
        <path
          class="bridge-pulse"
          d="M186 286 L228 286"
          :stroke="palette.bridgePulse"
          stroke-width="2.4"
          stroke-linecap="round"
        />
        <path
          d="M174 298 L234 298"
          :stroke="palette.bridgeSub"
          stroke-opacity="0.22"
          stroke-width="1.4"
          stroke-dasharray="4 4"
        />
        <path
          d="M552 286 L594 286"
          :stroke="palette.bridgeBase"
          stroke-opacity="0.32"
          stroke-width="3"
          stroke-linecap="round"
        />
        <path
          class="bridge-pulse pulse-delay"
          d="M552 286 L594 286"
          :stroke="palette.bridgePulse"
          stroke-width="2.4"
          stroke-linecap="round"
        />
        <path
          d="M546 298 L606 298"
          :stroke="palette.bridgeSub"
          stroke-opacity="0.22"
          stroke-width="1.4"
          stroke-dasharray="4 4"
        />
      </g>

      <!-- 左侧卫星等距底座 -->
      <g class="sat-pad-left">
        <polygon points="118,242 194,286 118,330 42,286" fill="url(#satTopGrad)" />
        <polygon points="42,286 118,330 118,346 42,302" fill="url(#satLeftGrad)" />
        <polygon points="194,286 118,330 118,346 194,302" fill="url(#satRightGrad)" />
        <polyline
          points="42,286 118,242 194,286 118,330 42,286"
          :stroke="palette.satEdge"
          stroke-opacity="0.58"
          stroke-width="1.2"
          fill="none"
        />
        <ellipse
          cx="118"
          cy="286"
          rx="28"
          ry="14"
          :stroke="palette.satRing"
          stroke-opacity="0.55"
          stroke-width="1.1"
          :fill="palette.bridgeBase"
          fill-opacity="0.15"
        />
      </g>

      <!-- 右侧卫星等距底座 -->
      <g class="sat-pad-right">
        <polygon points="662,242 738,286 662,330 586,286" fill="url(#satTopGrad)" />
        <polygon points="586,286 662,330 662,346 586,302" fill="url(#satLeftGrad)" />
        <polygon points="738,286 662,330 662,346 738,302" fill="url(#satRightGrad)" />
        <polyline
          points="586,286 662,242 738,286 662,330 586,286"
          :stroke="palette.satEdge"
          stroke-opacity="0.58"
          stroke-width="1.2"
          fill="none"
        />
      </g>

      <!-- 中央主等距底座 -->
      <g class="iso-pedestal">
        <polygon points="390,188 560,286 390,384 220,286" fill="url(#baseTopGrad)" />
        <polygon points="220,286 390,384 390,410 220,312" fill="url(#baseLeftGrad)" />
        <polygon points="560,286 390,384 390,410 560,312" fill="url(#baseRightGrad)" />

        <polyline
          points="220,286 390,188 560,286"
          :stroke="palette.baseEdgeBack"
          stroke-opacity="0.44"
          stroke-width="1.2"
          fill="none"
        />
        <polyline
          points="220,286 390,384 560,286"
          :stroke="palette.baseEdgeFront"
          stroke-opacity="0.76"
          stroke-width="1.6"
          fill="none"
        />
        <line
          x1="390"
          y1="384"
          x2="390"
          y2="410"
          :stroke="palette.baseSpine"
          stroke-opacity="0.45"
          stroke-width="1.2"
        />

        <!-- 底座顶面嵌入玻璃甲板与动态数据电路 -->
        <g transform="matrix(0.866, 0.5, -0.866, 0.5, 390, 286)">
          <rect
            x="-74"
            y="-74"
            width="148"
            height="148"
            rx="14"
            fill="url(#deckTopGrad)"
            :stroke="palette.deckStroke"
            stroke-opacity="0.5"
            stroke-width="1.2"
          />
          <line x1="-26" y1="-70" x2="-26" y2="70" stroke="#ffffff" stroke-opacity="0.1" stroke-width="1" />
          <line x1="26" y1="-70" x2="26" y2="70" stroke="#ffffff" stroke-opacity="0.1" stroke-width="1" />
          <line x1="-70" y1="-26" x2="70" y2="-26" stroke="#ffffff" stroke-opacity="0.1" stroke-width="1" />
          <line x1="-70" y1="26" x2="70" y2="26" stroke="#ffffff" stroke-opacity="0.1" stroke-width="1" />

          <!-- 贯通左右节点的数据流电路 -->
          <path
            d="M-54 52 L-54 6 L0 6 L0 -42 L50 -42"
            :stroke="palette.circuitPrimary"
            stroke-opacity="0.3"
            stroke-width="2.2"
            stroke-linecap="round"
            stroke-linejoin="round"
            fill="none"
          />
          <path
            class="circuit-pulse"
            d="M-54 52 L-54 6 L0 6 L0 -42 L50 -42"
            :stroke="palette.circuitPrimaryPulse"
            stroke-width="2.4"
            stroke-linecap="round"
            stroke-linejoin="round"
            fill="none"
          />
          <path
            d="M48 52 L48 16 L0 16"
            :stroke="palette.circuitSecondary"
            stroke-opacity="0.36"
            stroke-width="2"
            stroke-linecap="round"
            stroke-linejoin="round"
            fill="none"
          />
          <path
            class="circuit-pulse pulse-delay"
            d="M48 52 L48 16 L0 16"
            :stroke="palette.circuitSecondaryPulse"
            stroke-width="2.2"
            stroke-linecap="round"
            stroke-linejoin="round"
            fill="none"
          />
          <circle cx="-54" cy="52" r="4" :fill="palette.nodeDot1" />
          <circle cx="0" cy="6" r="4.6" fill="#ffffff" />
          <circle cx="50" cy="-42" r="4" :fill="palette.nodeDot2" />
          <circle cx="48" cy="52" r="3.6" :fill="palette.nodeDot3" />
        </g>

        <!-- 底座左侧状态指示灯条 -->
        <g transform="matrix(0.866, 0.5, 0, 1, 254, 318)">
          <rect x="0" y="0" width="26" height="4" rx="2" :fill="palette.led1" opacity="0.88" />
          <rect x="32" y="0" width="11" height="4" rx="2" :fill="palette.led2" opacity="0.68" />
          <rect x="49" y="0" width="6" height="4" rx="2" fill="#ffffff" opacity="0.52" />
        </g>
      </g>

      <!-- 远右侧全息光柱与浮空水晶节点 -->
      <g class="iso-hologram">
        <ellipse cx="662" cy="284" rx="36" ry="18" :fill="palette.holoBase" opacity="0.22" />
        <ellipse
          cx="662"
          cy="284"
          rx="26"
          ry="13"
          :stroke="palette.holoRing"
          stroke-opacity="0.74"
          stroke-width="1.3"
          :fill="palette.holoBase"
          fill-opacity="0.22"
        />
        <ellipse cx="662" cy="284" rx="13" ry="6.5" :fill="palette.holoCore" opacity="0.78" />

        <path
          d="M626 154 L636 284 A26 13 0 0 0 688 284 L698 154 Z"
          fill="url(#holoBeamGrad)"
          filter="url(#beamBlur)"
        />

        <g class="holo-crystal">
          <ellipse
            cx="662"
            cy="214"
            rx="32"
            ry="11"
            :stroke="palette.crystalOrbit"
            stroke-opacity="0.58"
            stroke-width="1.2"
            stroke-dasharray="4 4"
            fill="none"
          />
          <polygon points="662,166 686,192 662,205 638,192" :fill="palette.crystalTop" fill-opacity="0.96" />
          <polygon points="638,192 662,205 662,232 638,209" :fill="palette.crystalLeft" fill-opacity="0.88" />
          <polygon
            points="686,192 662,205 662,232 686,209"
            :fill="palette.crystalRight"
            fill-opacity="0.92"
          />
          <polyline
            points="638,192 662,166 686,192 662,205 638,192"
            stroke="#ffffff"
            stroke-width="1.1"
            stroke-opacity="0.88"
            fill="none"
          />
        </g>
      </g>

      <!-- 中央宽幅浮空玻璃控制台主屏 -->
      <g class="iso-main-screen">
        <!-- 3D 玻璃厚度背板 -->
        <g transform="matrix(0.866, -0.5, 0, 1, 212, 158)">
          <rect
            x="-6"
            y="3"
            width="252"
            height="162"
            rx="14"
            :fill="palette.screenBackFill"
            fill-opacity="0.34"
            :stroke="palette.screenBackStroke"
            stroke-opacity="0.4"
            stroke-width="1.2"
          />
        </g>

        <!-- 主屏前景高透磨砂玻璃面 -->
        <g transform="matrix(0.866, -0.5, 0, 1, 218, 154)">
          <rect
            x="0"
            y="0"
            width="252"
            height="162"
            rx="14"
            fill="url(#mainScreenBg)"
            stroke="#ffffff"
            stroke-opacity="0.9"
            stroke-width="1.6"
          />

          <!-- 顶栏标题条 -->
          <path
            d="M0 14 A14 14 0 0 1 14 0 L238 0 A14 14 0 0 1 252 14 L252 26 L0 26 Z"
            fill="url(#screenHeaderGrad)"
          />
          <circle cx="16" cy="13" r="3" :fill="palette.screenDot1" />
          <circle cx="27" cy="13" r="3" :fill="palette.screenDot2" />
          <circle cx="38" cy="13" r="3" :fill="palette.screenDot3" />
          <rect x="180" y="9" width="56" height="8" rx="4" fill="#ffffff" fill-opacity="0.22" />

          <!-- 屏幕内部曲线分析区 -->
          <rect
            x="14"
            y="36"
            width="150"
            height="78"
            rx="8"
            fill="#ffffff"
            fill-opacity="0.76"
            :stroke="palette.chartBorder"
            stroke-width="1"
          />
          <line x1="22" y1="56" x2="156" y2="56" :stroke="palette.chartGrid" stroke-width="1" />
          <line x1="22" y1="76" x2="156" y2="76" :stroke="palette.chartGrid" stroke-width="1" />
          <line x1="22" y1="96" x2="156" y2="96" :stroke="palette.chartGrid" stroke-width="1" />

          <path
            d="M22 102 C42 98, 52 70, 72 74 C92 78, 102 52, 124 56 C138 59, 146 46, 156 44 L156 106 L22 106 Z"
            fill="url(#chartAreaGrad)"
          />
          <path
            class="chart-line"
            d="M22 102 C42 98, 52 70, 72 74 C92 78, 102 52, 124 56 C138 59, 146 46, 156 44"
            stroke="url(#chartStrokeGrad)"
            stroke-width="2.6"
            stroke-linecap="round"
            fill="none"
          />
          <circle
            cx="72"
            cy="74"
            r="3.4"
            fill="#ffffff"
            :stroke="palette.chartStrokeStart"
            stroke-width="2"
          />
          <circle cx="124" cy="56" r="3.4" fill="#ffffff" :stroke="palette.chartStrokeMid" stroke-width="2" />
          <circle
            cx="156"
            cy="44"
            r="3.8"
            :fill="palette.chartStrokeEnd"
            stroke="#ffffff"
            stroke-width="1.6"
          />

          <!-- 右侧环形指标小卡 -->
          <rect
            x="172"
            y="36"
            width="66"
            height="78"
            rx="8"
            fill="#ffffff"
            fill-opacity="0.76"
            :stroke="palette.chartBorder"
            stroke-width="1"
          />
          <circle cx="205" cy="67" r="18" :stroke="palette.ringTrack" stroke-width="5" fill="none" />
          <circle
            cx="205"
            cy="67"
            r="18"
            :stroke="palette.ringArc"
            stroke-width="5"
            stroke-linecap="round"
            stroke-dasharray="84 114"
            transform="rotate(-90 205 67)"
            fill="none"
          />
          <rect x="187" y="95" width="36" height="5" rx="2.5" :fill="palette.metricSub" />
          <rect x="193" y="103" width="24" height="4" rx="2" fill="#cbd5e1" />

          <!-- 底部三枚微型概览条 -->
          <rect x="14" y="122" width="70" height="28" rx="6" fill="#ffffff" fill-opacity="0.82" />
          <rect x="22" y="130" width="26" height="4.5" rx="2.2" :fill="palette.metricBar1" opacity="0.85" />
          <rect x="22" y="139" width="48" height="4" rx="2" :fill="palette.metricSub" />

          <rect x="91" y="122" width="70" height="28" rx="6" fill="#ffffff" fill-opacity="0.82" />
          <rect x="99" y="130" width="30" height="4.5" rx="2.2" :fill="palette.metricBar2" opacity="0.85" />
          <rect x="99" y="139" width="44" height="4" rx="2" :fill="palette.metricSub" />

          <rect x="168" y="122" width="70" height="28" rx="6" fill="#ffffff" fill-opacity="0.82" />
          <rect x="176" y="130" width="24" height="4.5" rx="2.2" :fill="palette.metricBar3" opacity="0.85" />
          <rect x="176" y="139" width="48" height="4" rx="2" :fill="palette.metricSub" />

          <!-- 玻璃高光扫光层（严格裁切在屏幕内部） -->
          <g clip-path="url(#mainScreenClip)">
            <polygon class="screen-sheen" points="40,0 96,0 44,162 -12,162" fill="url(#sheenGrad)" />
          </g>
        </g>
      </g>

      <!-- 远左侧悬浮安全护盾模块 -->
      <g class="iso-shield-card">
        <g transform="matrix(0.866, 0.5, 0, 1, 74, 146)">
          <rect
            x="0"
            y="0"
            width="90"
            height="100"
            rx="13"
            fill="url(#shieldCardGrad)"
            :stroke="palette.shieldStroke"
            stroke-opacity="0.82"
            stroke-width="1.4"
          />
          <circle
            cx="45"
            cy="45"
            r="25"
            fill="#ffffff"
            fill-opacity="0.16"
            :stroke="palette.shieldRing"
            stroke-opacity="0.62"
            stroke-width="1.2"
          />
          <path
            d="M45 24 L62 31.5 V45 C62 56.5 54.4 65.2 45 69 C35.6 65.2 28 56.5 28 45 V31.5 Z"
            fill="url(#shieldFill)"
            :stroke="palette.shieldStroke"
            stroke-width="1.4"
          />
          <path
            d="M37.5 46 L43 51.5 L53.5 40"
            stroke="#ffffff"
            stroke-width="2.6"
            stroke-linecap="round"
            stroke-linejoin="round"
            fill="none"
          />
          <rect x="21" y="79" width="48" height="5" rx="2.5" fill="#ffffff" fill-opacity="0.8" />
        </g>
      </g>

      <!-- 前右悬浮柱状分析卡片 -->
      <g class="iso-mini-card">
        <g transform="matrix(0.866, -0.5, 0, 1, 396, 234)">
          <rect
            x="-4"
            y="3"
            width="124"
            height="82"
            rx="11"
            :fill="palette.screenBackFill"
            fill-opacity="0.28"
          />
          <rect
            x="0"
            y="0"
            width="124"
            height="82"
            rx="11"
            fill="url(#glassCardGrad)"
            stroke="#ffffff"
            stroke-opacity="0.94"
            stroke-width="1.4"
          />
          <circle cx="16" cy="17" r="5" :fill="palette.miniAccent" />
          <rect x="28" y="13" width="52" height="4.5" rx="2.2" fill="#1e293b" opacity="0.72" />
          <rect x="28" y="21" width="36" height="3.5" rx="1.8" fill="#64748b" opacity="0.55" />

          <rect x="16" y="50" width="11" height="19" rx="3" :fill="palette.bars[0]" />
          <rect x="33" y="41" width="11" height="28" rx="3" :fill="palette.bars[1]" />
          <rect x="50" y="45" width="11" height="24" rx="3" :fill="palette.bars[2]" />
          <rect x="67" y="34" width="11" height="35" rx="3" :fill="palette.bars[3]" />
          <rect x="84" y="39" width="11" height="30" rx="3" :fill="palette.bars[4]" />
          <rect x="101" y="30" width="11" height="39" rx="3" :fill="palette.bars[5]" />
        </g>
      </g>

      <!-- 上升发光微粒（双层柔光圆替代每帧重算的 SVG 高斯滤镜） -->
      <g>
        <g class="rise-dot d1">
          <circle cx="152" cy="248" r="7.5" :fill="palette.particles[0]" opacity="0.26" />
          <circle cx="152" cy="248" r="3" :fill="palette.particles[0]" />
        </g>
        <g class="rise-dot d2">
          <circle cx="272" cy="280" r="8.5" :fill="palette.particles[1]" opacity="0.24" />
          <circle cx="272" cy="280" r="3.4" :fill="palette.particles[1]" />
        </g>
        <g class="rise-dot d3">
          <circle cx="516" cy="264" r="8" :fill="palette.particles[2]" opacity="0.26" />
          <circle cx="516" cy="264" r="3.2" :fill="palette.particles[2]" />
        </g>
        <g class="rise-dot d4">
          <circle cx="628" cy="222" r="7" :fill="palette.particles[3]" opacity="0.24" />
          <circle cx="628" cy="222" r="2.8" :fill="palette.particles[3]" />
        </g>
        <g class="rise-dot d5">
          <circle cx="468" cy="158" r="6.5" :fill="palette.particles[4]" opacity="0.24" />
          <circle cx="468" cy="158" r="2.6" :fill="palette.particles[4]" />
        </g>
      </g>
    </svg>
  </div>
</template>

<style lang="scss" scoped>
.iso-stage-wrap {
  /* 按视口高度等比约束插画宽度（780 / 426 ≈ 1.831），兼顾宽屏气势与矮屏完整一屏展示 */
  width: min(100%, 880px, calc(var(--iso-max-vh, 45vh) * 1.831));
  margin: 4px 0 2px -10px;
  will-change: transform;
}

.iso-scene {
  display: block;
  width: 100%;
  height: auto;
  overflow: visible;
}

/* SVG 精细微动效 */
.iso-main-screen {
  animation: floatGentle 6.4s ease-in-out infinite;
}

.iso-shield-card {
  animation: floatGentle 5.6s ease-in-out 0.5s infinite;
}

.iso-mini-card {
  animation: floatGentle 5.8s ease-in-out 1.2s infinite;
}

.holo-crystal {
  animation: floatGentle 4.8s ease-in-out 0.3s infinite;
}

.chart-line {
  stroke-dasharray: 220;
  stroke-dashoffset: 0;
  animation: drawPulse 6s ease-in-out infinite;
}

.circuit-pulse {
  stroke-dasharray: 28 190;
  stroke-dashoffset: 218;
  animation: circuitFlow 4.2s linear infinite;
}

.circuit-pulse.pulse-delay {
  stroke-dasharray: 22 140;
  stroke-dashoffset: 162;
  animation-duration: 3.6s;
  animation-delay: 1.4s;
}

.bridge-pulse {
  stroke-dasharray: 12 42;
  stroke-dashoffset: 54;
  animation: bridgeFlow 2.6s linear infinite;
}

.bridge-pulse.pulse-delay {
  animation-delay: 1.2s;
}

.screen-sheen {
  animation: sheenSweep 6.5s ease-in-out infinite;
}

.rise-dot {
  animation: riseFloat 4.4s ease-in-out infinite;
}
.rise-dot.d2 {
  animation-delay: 0.9s;
}
.rise-dot.d3 {
  animation-delay: 1.8s;
}
.rise-dot.d4 {
  animation-delay: 2.5s;
}
.rise-dot.d5 {
  animation-delay: 3.2s;
}

.iso-stage-wrap.is-paused *,
.iso-stage-wrap.is-paused {
  animation-play-state: paused !important;
}

@keyframes floatGentle {
  0%,
  100% {
    transform: translateY(0px);
  }
  50% {
    transform: translateY(-8px);
  }
}

@keyframes riseFloat {
  0%,
  100% {
    transform: translateY(0px);
    opacity: 0.35;
  }
  50% {
    transform: translateY(-22px);
    opacity: 0.96;
  }
}

@keyframes drawPulse {
  0% {
    stroke-dashoffset: 220;
    opacity: 0.55;
  }
  38%,
  82% {
    stroke-dashoffset: 0;
    opacity: 1;
  }
  100% {
    stroke-dashoffset: 0;
    opacity: 0.78;
  }
}

@keyframes circuitFlow {
  0% {
    stroke-dashoffset: 218;
  }
  100% {
    stroke-dashoffset: 0;
  }
}

@keyframes bridgeFlow {
  0% {
    stroke-dashoffset: 54;
  }
  100% {
    stroke-dashoffset: 0;
  }
}

@keyframes sheenSweep {
  0%,
  62% {
    transform: translateX(-170px);
    opacity: 0;
  }
  72% {
    opacity: 0.75;
  }
  92%,
  100% {
    transform: translateX(280px);
    opacity: 0;
  }
}

@media (max-height: 780px) {
  .iso-stage-wrap {
    --iso-max-vh: 39vh;
    margin: 2px 0 0 -8px;
  }
}

@media (max-height: 660px) {
  .iso-stage-wrap {
    --iso-max-vh: 33vh;
    margin: 0 0 0 -6px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .iso-main-screen,
  .iso-shield-card,
  .iso-mini-card,
  .holo-crystal,
  .chart-line,
  .circuit-pulse,
  .bridge-pulse,
  .screen-sheen,
  .rise-dot {
    animation: none !important;
  }
}
</style>
