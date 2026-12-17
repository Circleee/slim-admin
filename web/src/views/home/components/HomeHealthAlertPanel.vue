<script setup lang="ts">
import { computed } from 'vue'
import type { ServerMonitorSnapshot } from '@/api/system'
import type { LevelCountItem } from '@/api/supervise'

const props = defineProps<{
  monitor: ServerMonitorSnapshot | null
  levelStats: LevelCountItem[]
  openAlerts: number
  hasMonitorPerm: boolean
  hasAlertPerm: boolean
}>()

const emit = defineEmits<{
  navigate: [path: string]
}>()

const RING_R = 29
const RING_C = 2 * Math.PI * RING_R

function clampPercent(v?: number | null): number {
  if (v === null || v === undefined || Number.isNaN(v)) return 0
  return Math.max(0, Math.min(100, Math.round(v)))
}

function gaugeColor(pct: number): string {
  if (pct >= 85) return '#dc2626'
  if (pct >= 65) return '#ea580c'
  return 'var(--slim-primary)'
}

const gauges = computed(() => {
  const cpu = clampPercent(props.monitor?.cpu.systemUsage)
  const mem = clampPercent(props.monitor?.memory.usagePercent)
  const pool = clampPercent(props.monitor?.pool.usagePercent)
  return [
    { key: 'cpu', label: 'CPU 负载', value: cpu, color: gaugeColor(cpu) },
    { key: 'mem', label: '内存占用', value: mem, color: gaugeColor(mem) },
    { key: 'pool', label: '连接池', value: pool, color: gaugeColor(pool) }
  ]
})

const levelItems = computed(() => {
  const defaults = [
    {
      levelCode: 'RED',
      levelName: '红色预警',
      colorHex: '#dc2626',
      routePath: '/sup/alerts/RED',
      openCount: 0
    },
    {
      levelCode: 'ORANGE',
      levelName: '橙色预警',
      colorHex: '#ea580c',
      routePath: '/sup/alerts/ORANGE',
      openCount: 0
    },
    {
      levelCode: 'YELLOW',
      levelName: '黄色预警',
      colorHex: '#ca8a04',
      routePath: '/sup/alerts/YELLOW',
      openCount: 0
    },
    {
      levelCode: 'BLUE',
      levelName: '蓝色预警',
      colorHex: '#2563eb',
      routePath: '/sup/alerts/BLUE',
      openCount: 0
    }
  ]
  if (!props.levelStats.length) return defaults
  return defaults.map((def) => {
    const matched = props.levelStats.find((s) => s.levelCode?.toUpperCase() === def.levelCode)
    if (!matched) return def
    return {
      ...def,
      levelName: matched.levelName || def.levelName,
      colorHex: matched.colorHex || def.colorHex,
      routePath: matched.routePath || def.routePath,
      openCount: matched.openCount || 0
    }
  })
})

const DONUT_R = 34
const DONUT_C = 2 * Math.PI * DONUT_R

const donutArcs = computed(() => {
  const total = levelItems.value.reduce((s, i) => s + i.openCount, 0)
  if (total <= 0) return []
  let acc = 0
  return levelItems.value
    .filter((i) => i.openCount > 0)
    .map((i) => {
      const len = (i.openCount / total) * DONUT_C
      const seg = {
        code: i.levelCode,
        color: i.colorHex,
        dasharray: `${len.toFixed(2)} ${(DONUT_C - len).toFixed(2)}`,
        dashoffset: `${(-acc).toFixed(2)}`
      }
      acc += len
      return seg
    })
})
</script>

<template>
  <div class="slim-card panel">
    <div class="panel-head">
      <div class="head-left">
        <span class="title-bar" />
        <h3>资源负载与预警分布</h3>
      </div>
      <el-button v-if="hasMonitorPerm" link type="primary" @click="emit('navigate', '/log/monitor')">
        服务监控
      </el-button>
    </div>

    <div class="panel-body">
      <!-- 上半：系统资源三环仪表 -->
      <div
        class="gauge-row"
        :class="{ 'is-clickable': hasMonitorPerm }"
        @click="hasMonitorPerm && emit('navigate', '/log/monitor')"
      >
        <div v-for="g in gauges" :key="g.key" class="gauge-item">
          <div class="gauge-ring-box">
            <svg viewBox="0 0 72 72" class="gauge-svg">
              <circle cx="36" cy="36" :r="RING_R" class="ring-track" />
              <circle
                cx="36"
                cy="36"
                :r="RING_R"
                class="ring-fill"
                :style="{
                  stroke: g.color,
                  strokeDasharray: `${RING_C}`,
                  strokeDashoffset: `${RING_C * (1 - g.value / 100)}`
                }"
              />
            </svg>
            <span class="gauge-num slim-mono">{{ monitor ? `${g.value}%` : '--' }}</span>
          </div>
          <span class="gauge-label">{{ g.label }}</span>
        </div>
      </div>

      <div class="section-divider" />

      <!-- 下半：四色预警环形分布 -->
      <div class="alert-dist">
        <div class="donut-box" @click="hasAlertPerm && emit('navigate', '/sup/center')">
          <svg viewBox="0 0 88 88" class="donut-svg">
            <circle cx="44" cy="44" :r="DONUT_R" class="donut-track" />
            <circle
              v-for="arc in donutArcs"
              :key="arc.code"
              cx="44"
              cy="44"
              :r="DONUT_R"
              class="donut-seg"
              :style="{
                stroke: arc.color,
                strokeDasharray: arc.dasharray,
                strokeDashoffset: arc.dashoffset
              }"
            />
          </svg>
          <div class="donut-center">
            <strong class="slim-mono">{{ openAlerts }}</strong>
            <span>待处置</span>
          </div>
        </div>

        <div class="level-grid">
          <button
            v-for="lv in levelItems"
            :key="lv.levelCode"
            type="button"
            class="level-chip"
            :disabled="!hasAlertPerm"
            @click="emit('navigate', lv.routePath)"
          >
            <span class="lv-dot" :style="{ backgroundColor: lv.colorHex }" />
            <span class="lv-name">{{ lv.levelName }}</span>
            <strong class="lv-count slim-mono">{{ lv.openCount }}</strong>
          </button>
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
  gap: 10px;
}

.head-left {
  display: flex;
  align-items: center;
  gap: 10px;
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

.panel-body {
  flex: 1;
  padding: 14px 18px;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  gap: 12px;
}

.gauge-row {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px;

  &.is-clickable {
    cursor: pointer;
  }
}

.gauge-item {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
}

.gauge-ring-box {
  position: relative;
  width: 72px;
  height: 72px;
}

.gauge-svg {
  width: 100%;
  height: 100%;
  transform: rotate(-90deg);
}

.ring-track {
  fill: none;
  stroke: var(--slim-bg-subtle);
  stroke-width: 6;
}

.ring-fill {
  fill: none;
  stroke-width: 6;
  stroke-linecap: round;
  transition: stroke-dashoffset 0.5s ease;
}

.gauge-num {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 13.5px;
  font-weight: 700;
  color: var(--slim-text-primary);
}

.gauge-label {
  font-size: 12.5px;
  color: var(--slim-text-secondary);
}

.section-divider {
  height: 1px;
  background: var(--slim-border);
}

.alert-dist {
  display: flex;
  align-items: center;
  gap: 16px;
}

.donut-box {
  position: relative;
  width: 88px;
  height: 88px;
  flex-shrink: 0;
  cursor: pointer;
}

.donut-svg {
  width: 100%;
  height: 100%;
  transform: rotate(-90deg);
}

.donut-track {
  fill: none;
  stroke: var(--slim-bg-subtle);
  stroke-width: 9;
}

.donut-seg {
  fill: none;
  stroke-width: 9;
  transition: stroke-dasharray 0.45s ease;
}

.donut-center {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  line-height: 1.2;

  strong {
    font-size: 18px;
    font-weight: 700;
    color: var(--slim-text-primary);
  }

  span {
    font-size: 11px;
    color: var(--slim-text-muted);
  }
}

.level-grid {
  flex: 1;
  min-width: 0;
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px;
}

.level-chip {
  border: 1px solid var(--slim-border);
  background: var(--slim-bg-subtle);
  border-radius: var(--slim-radius);
  padding: 7px 10px;
  display: flex;
  align-items: center;
  gap: 7px;
  font-family: var(--slim-font-sans);
  font-size: 12.5px;
  color: var(--slim-text-secondary);
  cursor: pointer;
  transition:
    border-color 0.14s ease,
    background-color 0.14s ease;

  &:hover:not(:disabled) {
    border-color: var(--slim-primary);
    background: var(--slim-bg-surface);
    color: var(--slim-text-primary);
  }

  &:disabled {
    cursor: default;
  }
}

.lv-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  flex-shrink: 0;
}

.lv-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.lv-count {
  margin-left: auto;
  font-size: 13px;
  font-weight: 700;
  color: var(--slim-text-primary);
}
</style>
