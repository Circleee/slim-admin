<script setup lang="ts">
import { computed, ref } from 'vue'
import type { DailyActivityPoint } from '@/api/system'

const props = defineProps<{
  points: DailyActivityPoint[]
  days: number
  loading?: boolean
}>()

const emit = defineEmits<{
  'change-days': [days: number]
}>()

const hoverIndex = ref<number | null>(null)

const W = 680
const H = 228
const PAD_L = 42
const PAD_R = 20
const PAD_T = 18
const PAD_B = 30
const PLOT_W = W - PAD_L - PAD_R
const PLOT_H = H - PAD_T - PAD_B

const yMax = computed(() => {
  let max = 0
  for (const p of props.points) {
    if (p.operCount > max) max = p.operCount
    if (p.loginCount > max) max = p.loginCount
  }
  if (max <= 4) return 4
  const step = Math.ceil(max / 4)
  return step * 4
})

const yTicks = computed(() => {
  const m = yMax.value
  return [m, Math.round((m * 3) / 4), Math.round(m / 2), Math.round(m / 4), 0].map((val) => ({
    val,
    y: PAD_T + PLOT_H - (val / m) * PLOT_H
  }))
})

interface CoordPoint {
  x: number
  yOper: number
  yLogin: number
  raw: DailyActivityPoint
}

const coords = computed<CoordPoint[]>(() => {
  const pts = props.points
  if (!pts.length) return []
  const max = yMax.value
  return pts.map((raw, i) => {
    const x = pts.length === 1 ? PAD_L + PLOT_W / 2 : PAD_L + (i / (pts.length - 1)) * PLOT_W
    const yOper = PAD_T + PLOT_H - (raw.operCount / max) * PLOT_H
    const yLogin = PAD_T + PLOT_H - (raw.loginCount / max) * PLOT_H
    return { x, yOper, yLogin, raw }
  })
})

function smoothPath(pts: Array<{ x: number; y: number }>): string {
  if (!pts.length) return ''
  if (pts.length === 1) return `M${pts[0].x.toFixed(1)},${pts[0].y.toFixed(1)}`
  let d = `M${pts[0].x.toFixed(1)},${pts[0].y.toFixed(1)}`
  for (let i = 1; i < pts.length; i++) {
    const prev = pts[i - 1]
    const curr = pts[i]
    const cx = ((prev.x + curr.x) / 2).toFixed(1)
    d += ` C${cx},${prev.y.toFixed(1)} ${cx},${curr.y.toFixed(1)} ${curr.x.toFixed(1)},${curr.y.toFixed(1)}`
  }
  return d
}

const operLinePath = computed(() => smoothPath(coords.value.map((c) => ({ x: c.x, y: c.yOper }))))
const loginLinePath = computed(() => smoothPath(coords.value.map((c) => ({ x: c.x, y: c.yLogin }))))

const operAreaPath = computed(() => {
  if (coords.value.length < 2) return ''
  const first = coords.value[0]
  const last = coords.value[coords.value.length - 1]
  const baseY = (PAD_T + PLOT_H).toFixed(1)
  return `${operLinePath.value} L${last.x.toFixed(1)},${baseY} L${first.x.toFixed(1)},${baseY} Z`
})

const totalOpers = computed(() => props.points.reduce((s, p) => s + p.operCount, 0))
const totalLogins = computed(() => props.points.reduce((s, p) => s + p.loginCount, 0))

const hoveredCoord = computed(() => {
  if (hoverIndex.value === null) return null
  return coords.value[hoverIndex.value] || null
})

function shouldShowXLabel(index: number): boolean {
  const len = coords.value.length
  if (len <= 8) return true
  return index === 0 || index === len - 1 || index % 2 === 0
}
</script>

<template>
  <div v-loading="loading" class="slim-card panel">
    <div class="panel-head">
      <div class="head-left">
        <span class="title-bar" />
        <h3>系统活跃趋势</h3>
        <div class="legend-group">
          <span class="legend-item">
            <i class="legend-dot dot-oper" />
            <span>操作频次</span>
            <strong class="slim-mono">{{ totalOpers }}</strong>
          </span>
          <span class="legend-item">
            <i class="legend-dot dot-login" />
            <span>登录人次</span>
            <strong class="slim-mono">{{ totalLogins }}</strong>
          </span>
        </div>
      </div>

      <div class="period-switch">
        <button
          type="button"
          class="period-btn"
          :class="{ active: days === 7 }"
          @click="emit('change-days', 7)"
        >
          近 7 天
        </button>
        <button
          type="button"
          class="period-btn"
          :class="{ active: days === 14 }"
          @click="emit('change-days', 14)"
        >
          近 14 天
        </button>
      </div>
    </div>

    <div class="chart-wrap" @mouseleave="hoverIndex = null">
      <svg class="trend-svg" :viewBox="`0 0 ${W} ${H}`" preserveAspectRatio="none">
        <defs>
          <linearGradient id="slimTrendAreaGrad" x1="0" y1="0" x2="0" y2="1">
            <stop offset="0%" stop-color="var(--slim-primary)" stop-opacity="0.22" />
            <stop offset="100%" stop-color="var(--slim-primary)" stop-opacity="0.01" />
          </linearGradient>
        </defs>

        <!-- 水平网格线与纵轴刻度 -->
        <g v-for="t in yTicks" :key="t.val">
          <line
            :x1="PAD_L"
            :x2="W - PAD_R"
            :y1="t.y"
            :y2="t.y"
            class="grid-line"
            :stroke-dasharray="t.val === 0 ? undefined : '3 4'"
          />
          <text :x="PAD_L - 8" :y="t.y + 4" text-anchor="end" class="axis-label slim-mono">{{ t.val }}</text>
        </g>

        <!-- 操作频次渐变面积与曲线 -->
        <path v-if="operAreaPath" :d="operAreaPath" fill="url(#slimTrendAreaGrad)" />
        <path v-if="operLinePath" :d="operLinePath" class="line-oper" fill="none" />

        <!-- 登录人次曲线 -->
        <path v-if="loginLinePath" :d="loginLinePath" class="line-login" fill="none" />

        <!-- 悬停引导线 -->
        <line
          v-if="hoveredCoord"
          :x1="hoveredCoord.x"
          :x2="hoveredCoord.x"
          :y1="PAD_T"
          :y2="PAD_T + PLOT_H"
          class="hover-guide"
        />

        <!-- 数据点与交互热区 -->
        <g v-for="(c, idx) in coords" :key="c.raw.date">
          <circle :cx="c.x" :cy="c.yOper" :r="hoverIndex === idx ? 5 : 3" class="dot-oper-svg" />
          <circle :cx="c.x" :cy="c.yLogin" :r="hoverIndex === idx ? 4.5 : 2.8" class="dot-login-svg" />
          <text
            v-if="shouldShowXLabel(idx)"
            :x="c.x"
            :y="H - 8"
            text-anchor="middle"
            class="axis-label slim-mono"
          >
            {{ c.raw.label }}
          </text>
          <rect
            :x="c.x - Math.max(18, PLOT_W / Math.max(coords.length * 2, 2))"
            :y="PAD_T"
            :width="Math.max(36, PLOT_W / Math.max(coords.length, 1))"
            :height="PLOT_H + 18"
            fill="transparent"
            class="hit-zone"
            @mouseenter="hoverIndex = idx"
          />
        </g>
      </svg>

      <!-- 悬停浮层 -->
      <div
        v-if="hoveredCoord"
        class="chart-tooltip"
        :style="{ left: `${Math.min(76, Math.max(8, (hoveredCoord.x / W) * 100))}%` }"
      >
        <div class="tt-date slim-mono">{{ hoveredCoord.raw.date }}</div>
        <div class="tt-row">
          <i class="legend-dot dot-oper" />
          <span>操作频次</span>
          <strong class="slim-mono">{{ hoveredCoord.raw.operCount }}</strong>
        </div>
        <div class="tt-row">
          <i class="legend-dot dot-login" />
          <span>登录人次</span>
          <strong class="slim-mono">{{ hoveredCoord.raw.loginCount }}</strong>
        </div>
        <div v-if="hoveredCoord.raw.failLoginCount > 0" class="tt-row is-fail">
          <span>失败登录</span>
          <strong class="slim-mono">{{ hoveredCoord.raw.failLoginCount }}</strong>
        </div>
      </div>
    </div>
  </div>
</template>

<style lang="scss" scoped>
.panel {
  height: 100%;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.panel-head {
  padding: 13px 18px;
  border-bottom: 1px solid var(--slim-border);
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px;
}

.head-left {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
}

.title-bar {
  width: 3px;
  height: 15px;
  border-radius: 2px;
  background: var(--slim-primary);
}

.panel-head h3 {
  margin: 0;
  font-size: 15px;
  font-weight: 700;
  color: var(--slim-text-primary);
}

.legend-group {
  display: inline-flex;
  align-items: center;
  gap: 14px;
  font-size: 12.5px;
  color: var(--slim-text-secondary);
}

.legend-item {
  display: inline-flex;
  align-items: center;
  gap: 5px;

  strong {
    color: var(--slim-text-primary);
  }
}

.legend-dot {
  display: inline-block;
  width: 8px;
  height: 8px;
  border-radius: 50%;

  &.dot-oper {
    background: var(--slim-primary);
  }

  &.dot-login {
    background: #10b981;
  }
}

.period-switch {
  display: inline-flex;
  padding: 2px;
  border-radius: var(--slim-radius);
  background: var(--slim-bg-subtle);
  border: 1px solid var(--slim-border);
  gap: 2px;
}

.period-btn {
  border: 0;
  background: transparent;
  padding: 4px 10px;
  border-radius: calc(var(--slim-radius) - 2px);
  font-family: var(--slim-font-sans);
  font-size: 12.5px;
  color: var(--slim-text-secondary);
  cursor: pointer;

  &.active {
    background: var(--slim-bg-surface);
    color: var(--slim-primary);
    font-weight: 600;
    box-shadow: 0 1px 2px rgba(15, 23, 42, 0.06);
  }
}

.chart-wrap {
  position: relative;
  flex: 1;
  min-height: 224px;
  padding: 10px 14px 8px;
  display: flex;
  align-items: center;
}

.trend-svg {
  width: 100%;
  height: 228px;
  display: block;
}

.grid-line {
  stroke: var(--slim-border);
  stroke-width: 1;
}

.axis-label {
  font-size: 11px;
  fill: var(--slim-text-muted);
}

.line-oper {
  stroke: var(--slim-primary);
  stroke-width: 2.4;
  stroke-linecap: round;
  stroke-linejoin: round;
}

.line-login {
  stroke: #10b981;
  stroke-width: 2.2;
  stroke-linecap: round;
  stroke-linejoin: round;
}

.dot-oper-svg {
  fill: var(--slim-bg-surface);
  stroke: var(--slim-primary);
  stroke-width: 2;
  transition: r 0.14s ease;
}

.dot-login-svg {
  fill: var(--slim-bg-surface);
  stroke: #10b981;
  stroke-width: 2;
  transition: r 0.14s ease;
}

.hover-guide {
  stroke: var(--slim-border-strong);
  stroke-width: 1;
  stroke-dasharray: 3 3;
}

.hit-zone {
  cursor: pointer;
}

.chart-tooltip {
  position: absolute;
  top: 14px;
  transform: translateX(-20%);
  min-width: 142px;
  padding: 9px 12px;
  border-radius: var(--slim-radius);
  background: var(--slim-bg-surface);
  border: 1px solid var(--slim-border-strong);
  box-shadow: 0 8px 22px rgba(15, 23, 42, 0.12);
  pointer-events: none;
  z-index: 4;
}

.tt-date {
  font-size: 12px;
  font-weight: 600;
  color: var(--slim-text-primary);
  margin-bottom: 6px;
}

.tt-row {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: var(--slim-text-secondary);
  line-height: 1.7;

  strong {
    margin-left: auto;
    color: var(--slim-text-primary);
  }

  &.is-fail strong {
    color: #dc2626;
  }
}
</style>
