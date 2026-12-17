<script setup lang="ts">
import { computed } from 'vue'
import type { DailyActivityPoint } from '@/api/system'
import type { LevelCountItem } from '@/api/supervise'

const props = defineProps<{
  todayLogins: number | null
  todayFailedLogins: number
  todayOperations: number | null
  trendPoints: DailyActivityPoint[]
  trendError?: boolean
  openAlerts: number | null
  levelStats: LevelCountItem[]
  hasAlertPerm: boolean
  alertError?: boolean
  unreadMessages: number | null
  inboxError?: boolean
  flowEnabled: boolean
  flowTodoCount: number | null
  flowError?: boolean
  healthScore: number | null
  cpuUsage: number | null
  memoryUsage: number | null
  onlineCount: number | null
  hasMonitorPerm: boolean
  monitorError?: boolean
}>()

const emit = defineEmits<{
  navigate: [path: string]
}>()

const todayTotalActivity = computed<number | null>(() => {
  if (props.todayLogins === null || props.todayOperations === null) return null
  return props.todayLogins + props.todayOperations
})

const totalPendingWork = computed<number | null>(() => {
  if (props.unreadMessages === null && (!props.flowEnabled || props.flowTodoCount === null)) {
    return null
  }
  return (props.unreadMessages ?? 0) + (props.flowEnabled ? (props.flowTodoCount ?? 0) : 0)
})

const sparklinePath = computed(() => {
  const pts = props.trendPoints
  if (!pts.length) return ''
  const vals = pts.map((p) => p.loginCount + p.operCount)
  const max = Math.max(...vals, 1)
  const w = 88
  const h = 28
  return vals
    .map((v, i) => {
      const x = pts.length === 1 ? w / 2 : (i / (pts.length - 1)) * w
      const y = h - 3 - (v / max) * (h - 6)
      return `${i === 0 ? 'M' : 'L'}${x.toFixed(1)},${y.toFixed(1)}`
    })
    .join(' ')
})

const levelMap = computed(() => {
  const map: Record<string, { name: string; color: string; count: number }> = {
    RED: { name: '红', color: '#dc2626', count: 0 },
    ORANGE: { name: '橙', color: '#ea580c', count: 0 },
    YELLOW: { name: '黄', color: '#ca8a04', count: 0 },
    BLUE: { name: '蓝', color: '#2563eb', count: 0 }
  }
  for (const item of props.levelStats) {
    const code = item.levelCode?.toUpperCase()
    if (code && map[code]) {
      map[code].count = item.openCount || 0
      if (item.colorHex) map[code].color = item.colorHex
    }
  }
  return map
})

const alertSegments = computed(() => {
  const items = [levelMap.value.RED, levelMap.value.ORANGE, levelMap.value.YELLOW, levelMap.value.BLUE]
  const total = items.reduce((s, x) => s + x.count, 0)
  if (total <= 0) return []
  return items
    .filter((x) => x.count > 0)
    .map((x) => ({
      color: x.color,
      width: `${Math.max(10, Math.round((x.count / total) * 100))}%`
    }))
})

const alertPill = computed(() => {
  if (props.alertError && props.openAlerts === null) return { label: '暂不可用', cls: 'pill-warn' }
  if (props.alertError) return { label: '刷新失败', cls: 'pill-warn' }
  if (props.openAlerts === null) return { label: '加载中', cls: 'pill-info' }
  return props.openAlerts > 0 ? { label: '待闭环', cls: 'pill-danger' } : { label: '无积压', cls: 'pill-ok' }
})

const pendingPill = computed(() => {
  const hasErr = Boolean(props.inboxError || (props.flowEnabled && props.flowError))
  if (hasErr && totalPendingWork.value === null) return { label: '暂不可用', cls: 'pill-warn' }
  if (hasErr) return { label: '部分异常', cls: 'pill-warn' }
  if (totalPendingWork.value === null) return { label: '加载中', cls: 'pill-info' }
  return totalPendingWork.value > 0
    ? { label: '待处理', cls: 'pill-info' }
    : { label: '已清零', cls: 'pill-ok' }
})

const healthStatus = computed(() => {
  if (props.monitorError && props.healthScore === null) return { label: '暂不可用', tone: 'warn' }
  if (props.monitorError) return { label: '刷新失败', tone: 'warn' }
  if (props.healthScore === null) return { label: '运行平稳', tone: 'ok' }
  if (props.healthScore >= 80) return { label: '运行平稳', tone: 'ok' }
  if (props.healthScore >= 60) return { label: '负载偏高', tone: 'warn' }
  return { label: '需要关注', tone: 'danger' }
})
</script>

<template>
  <section class="cockpit-kpis">
    <!-- 1. 今日活跃与登录 -->
    <div class="slim-card kpi-card tone-primary" @click="emit('navigate', '/log/login')">
      <div class="kpi-head">
        <div class="kpi-title-group">
          <span class="kpi-icon icon-primary">
            <el-icon :size="18"><TrendCharts /></el-icon>
          </span>
          <span class="kpi-title">今日活跃与登录</span>
        </div>
        <svg v-if="sparklinePath" class="kpi-sparkline" viewBox="0 0 88 28" aria-hidden="true">
          <path
            :d="sparklinePath"
            fill="none"
            stroke="currentColor"
            stroke-width="2"
            stroke-linecap="round"
          />
        </svg>
      </div>
      <div class="kpi-value-row">
        <strong class="kpi-value slim-mono">
          {{ todayTotalActivity !== null ? todayTotalActivity : '--' }}
        </strong>
        <span class="kpi-unit">{{ trendError && todayTotalActivity === null ? '暂不可用' : '次交互' }}</span>
      </div>
      <div class="kpi-foot">
        <span v-if="todayLogins !== null && todayOperations !== null">
          登录
          <strong class="slim-mono">{{ todayLogins }}</strong>
          · 操作
          <strong class="slim-mono">{{ todayOperations }}</strong>
          <template v-if="todayFailedLogins > 0">
            ·
            <span class="warn-num">失败 {{ todayFailedLogins }}</span>
          </template>
        </span>
        <span v-else class="warn-num">{{ trendError ? '活跃数据加载失败' : '正在加载...' }}</span>
        <span class="kpi-link">登录日志</span>
      </div>
    </div>

    <!-- 2. 待处置预警 -->
    <div
      class="slim-card kpi-card tone-danger"
      @click="emit('navigate', hasAlertPerm ? '/sup/center' : '/sys/message')"
    >
      <div class="kpi-head">
        <div class="kpi-title-group">
          <span class="kpi-icon icon-danger">
            <el-icon :size="18"><Warning /></el-icon>
          </span>
          <span class="kpi-title">待处置预警</span>
        </div>
        <span class="kpi-pill" :class="alertPill.cls">
          {{ alertPill.label }}
        </span>
      </div>
      <div class="kpi-value-row">
        <strong class="kpi-value slim-mono">{{ openAlerts !== null ? openAlerts : '--' }}</strong>
        <span class="kpi-unit">{{ alertError && openAlerts === null ? '暂不可用' : '条预警' }}</span>
      </div>
      <div class="alert-seg-bar">
        <template v-if="alertSegments.length">
          <span
            v-for="(seg, idx) in alertSegments"
            :key="idx"
            class="alert-seg"
            :style="{ width: seg.width, backgroundColor: seg.color }"
          />
        </template>
        <span v-else class="alert-seg-empty" />
      </div>
      <div class="kpi-foot">
        <span v-if="openAlerts !== null" class="slim-mono">
          红 {{ levelMap.RED.count }} · 橙 {{ levelMap.ORANGE.count }} · 黄 {{ levelMap.YELLOW.count }} · 蓝
          {{ levelMap.BLUE.count }}
        </span>
        <span v-else class="warn-num">{{ alertError ? '预警数据加载失败' : '正在加载...' }}</span>
        <span class="kpi-link">预警台账</span>
      </div>
    </div>

    <!-- 3. 消息与待办 -->
    <div class="slim-card kpi-card tone-info" @click="emit('navigate', '/sys/message')">
      <div class="kpi-head">
        <div class="kpi-title-group">
          <span class="kpi-icon icon-info">
            <el-icon :size="18"><Message /></el-icon>
          </span>
          <span class="kpi-title">{{ flowEnabled ? '消息与审批待办' : '未读站内消息' }}</span>
        </div>
        <span class="kpi-pill" :class="pendingPill.cls">{{ pendingPill.label }}</span>
      </div>
      <div class="kpi-value-row">
        <strong class="kpi-value slim-mono">
          {{ totalPendingWork !== null ? totalPendingWork : '--' }}
        </strong>
        <span class="kpi-unit">
          {{ (inboxError || flowError) && totalPendingWork === null ? '暂不可用' : '条待处理' }}
        </span>
      </div>
      <div class="kpi-foot">
        <span>
          未读消息
          <strong class="slim-mono">{{ unreadMessages !== null ? unreadMessages : '--' }}</strong>
          <template v-if="flowEnabled">
            · 审批待办
            <strong class="slim-mono">{{ flowTodoCount !== null ? flowTodoCount : '--' }}</strong>
          </template>
        </span>
        <span class="kpi-link">我的消息</span>
      </div>
    </div>

    <!-- 4. 系统运行健康度 -->
    <div
      class="slim-card kpi-card tone-success"
      @click="emit('navigate', hasMonitorPerm ? '/log/monitor' : '/log/online')"
    >
      <div class="kpi-head">
        <div class="kpi-title-group">
          <span class="kpi-icon icon-success">
            <el-icon :size="18"><Cpu /></el-icon>
          </span>
          <span class="kpi-title">{{ hasMonitorPerm ? '系统运行健康度' : '当前在线会话' }}</span>
        </div>
        <span class="live-chip" :class="`is-${healthStatus.tone}`">
          <span class="live-dot" />
          <span>{{ healthStatus.label }}</span>
        </span>
      </div>
      <div class="kpi-value-row">
        <strong class="kpi-value slim-mono">
          {{
            hasMonitorPerm
              ? healthScore !== null
                ? `${healthScore}%`
                : '--'
              : onlineCount !== null
                ? onlineCount
                : '--'
          }}
        </strong>
        <span class="kpi-unit">
          {{
            monitorError && healthScore === null && onlineCount === null
              ? '暂不可用'
              : hasMonitorPerm
                ? '综合评分'
                : '在线会话'
          }}
        </span>
      </div>
      <div class="kpi-foot">
        <span v-if="cpuUsage !== null && memoryUsage !== null" class="slim-mono">
          CPU {{ cpuUsage }}% · 内存 {{ memoryUsage }}% · 在线 {{ onlineCount ?? '--' }}
        </span>
        <span v-else-if="onlineCount !== null">在线会话 {{ onlineCount }} 个</span>
        <span v-else class="warn-num">{{ monitorError ? '监控数据加载失败' : '正在加载...' }}</span>
        <span class="kpi-link">{{ hasMonitorPerm ? '服务监控' : '在线用户' }}</span>
      </div>
    </div>
  </section>
</template>

<style lang="scss" scoped>
.cockpit-kpis {
  width: 100%;
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
}

.kpi-card {
  position: relative;
  padding: 16px 20px 14px;
  display: flex;
  flex-direction: column;
  gap: 10px;
  cursor: pointer;
  overflow: hidden;
  transition:
    transform 0.16s ease,
    border-color 0.16s ease,
    box-shadow 0.2s ease;

  &::before {
    content: '';
    position: absolute;
    inset: 0 0 auto 0;
    height: 3px;
  }

  &.tone-primary::before {
    background: linear-gradient(
      90deg,
      var(--slim-primary),
      color-mix(in srgb, var(--slim-primary) 30%, transparent)
    );
  }

  &.tone-danger::before {
    background: linear-gradient(90deg, #dc2626, #ea580c, #ca8a04, #2563eb);
  }

  &.tone-info::before {
    background: linear-gradient(
      90deg,
      var(--slim-info),
      color-mix(in srgb, var(--slim-info) 30%, transparent)
    );
  }

  &.tone-success::before {
    background: linear-gradient(
      90deg,
      var(--slim-success),
      color-mix(in srgb, var(--slim-success) 30%, transparent)
    );
  }

  &:hover {
    transform: translateY(-2px);
    border-color: var(--slim-border-strong);
    box-shadow: 0 10px 24px -10px rgba(15, 23, 42, 0.12);
  }
}

.kpi-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.kpi-title-group {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.kpi-icon {
  width: 34px;
  height: 34px;
  border-radius: 9px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;

  &.icon-primary {
    background: var(--slim-primary-soft);
    color: var(--slim-primary);
  }

  &.icon-danger {
    background: color-mix(in srgb, #dc2626 12%, transparent);
    color: #dc2626;
  }

  &.icon-info {
    background: var(--slim-info-soft);
    color: var(--slim-info);
  }

  &.icon-success {
    background: var(--slim-success-soft);
    color: var(--slim-success);
  }
}

.kpi-title {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--slim-text-secondary);
  white-space: nowrap;
}

.kpi-sparkline {
  width: 88px;
  height: 28px;
  color: var(--slim-primary);
  flex-shrink: 0;
}

.kpi-value-row {
  display: flex;
  align-items: baseline;
  gap: 6px;
}

.kpi-value {
  font-size: 28px;
  font-weight: 700;
  line-height: 1.15;
  color: var(--slim-text-primary);
}

.kpi-unit {
  font-size: 12.5px;
  color: var(--slim-text-muted);
}

.kpi-pill {
  padding: 2px 9px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 500;
  flex-shrink: 0;

  &.pill-danger {
    background: color-mix(in srgb, #dc2626 12%, transparent);
    color: #dc2626;
  }

  &.pill-ok {
    background: var(--slim-success-soft);
    color: var(--slim-success);
  }

  &.pill-info {
    background: var(--slim-info-soft);
    color: var(--slim-info);
  }

  &.pill-warn {
    background: color-mix(in srgb, #d97706 14%, transparent);
    color: #b45309;
  }
}

.alert-seg-bar {
  width: 100%;
  height: 5px;
  border-radius: 999px;
  background: var(--slim-bg-subtle);
  overflow: hidden;
  display: flex;
  gap: 2px;
}

.alert-seg {
  height: 100%;
  border-radius: 999px;
}

.alert-seg-empty {
  width: 100%;
  height: 100%;
  background: color-mix(in srgb, var(--slim-success) 35%, var(--slim-bg-subtle));
}

.live-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 2px 9px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 500;

  &.is-ok {
    background: var(--slim-success-soft);
    color: var(--slim-success);
  }

  &.is-warn {
    background: var(--slim-warning-soft);
    color: var(--slim-warning);
  }

  &.is-danger {
    background: color-mix(in srgb, #dc2626 12%, transparent);
    color: #dc2626;
  }
}

.live-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: currentColor;
  box-shadow: 0 0 0 3px color-mix(in srgb, currentColor 22%, transparent);
}

.kpi-foot {
  margin-top: auto;
  padding-top: 9px;
  border-top: 1px dashed var(--slim-border);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  font-size: 12.5px;
  color: var(--slim-text-secondary);
}

.kpi-link {
  color: var(--slim-primary);
  font-weight: 500;
  flex-shrink: 0;
}

.warn-num {
  color: #dc2626;
  font-weight: 600;
}

@media (max-width: 1240px) {
  .cockpit-kpis {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 680px) {
  .cockpit-kpis {
    grid-template-columns: 1fr;
  }
}
</style>
