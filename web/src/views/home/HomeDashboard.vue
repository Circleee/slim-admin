<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  fetchActivityTrend,
  fetchJobPage,
  fetchMyMessageSummary,
  fetchOnlineUserPage,
  fetchOperLogPage,
  fetchServerMonitor,
  markAllMessagesReadApi,
  markMessageReadApi,
  type ActivityTrendSummary,
  type JobRecord,
  type OperLogRecord,
  type ServerMonitorSnapshot,
  type UserMessageRecord
} from '@/api/system'
import {
  fetchCdcSourcePage,
  fetchSuperviseOverview,
  type CdcSourceRecord,
  type SuperviseOverview
} from '@/api/supervise'
import { fetchFlowBadge } from '@/api/flow'
import { useUserStore } from '@/stores/user'
import HomeCockpitKpis from './components/HomeCockpitKpis.vue'
import HomeHealthAlertPanel from './components/HomeHealthAlertPanel.vue'
import HomeMessagePanel from './components/HomeMessagePanel.vue'
import HomeRuntimePanel from './components/HomeRuntimePanel.vue'
import HomeTrendChart from './components/HomeTrendChart.vue'

const router = useRouter()
const userStore = useUserStore()
const FLOW_ENABLED = import.meta.env.VITE_ENABLE_FLOW !== 'false'

const loading = ref(false)
const refreshing = ref(false)
const trendLoading = ref(false)
const trendDays = ref(7)
const lastUpdatedText = ref('')

// 趋势、预警、消息、审批、监控与任务状态
const trend = ref<ActivityTrendSummary>({
  todayLogins: 0,
  todayFailedLogins: 0,
  todayOperations: 0,
  yesterdayLogins: 0,
  points: []
})
const superviseOverview = ref<SuperviseOverview | null>(null)
const recentMessages = ref<UserMessageRecord[]>([])
const unreadMessages = ref(0)
const flowTodoCount = ref(0)
const monitor = ref<ServerMonitorSnapshot | null>(null)
const onlineCount = ref(1)
const jobs = ref<JobRecord[]>([])
const cdcSources = ref<CdcSourceRecord[]>([])
const operLogs = ref<OperLogRecord[]>([])

const hasAlertPerm = computed(() => userStore.hasPerm('sup:alert:list'))
const hasMonitorPerm = computed(() => userStore.hasPerm('sys:monitor:view'))
const hasOnlinePerm = computed(() => userStore.hasPerm('sys:online:list'))
const hasJobPerm = computed(() => userStore.hasPerm('sys:job:list'))
const hasCdcPerm = computed(() => userStore.hasPerm('sup:cdc:list'))
const hasOperLogPerm = computed(() => userStore.hasPerm('sys:operlog:list'))

const cpuUsage = computed(() => (monitor.value ? Math.round(monitor.value.cpu.systemUsage || 0) : null))
const memoryUsage = computed(() =>
  monitor.value ? Math.round(monitor.value.memory.usagePercent || 0) : null
)

const healthScore = computed<number | null>(() => {
  if (!monitor.value) return null
  const cpu = monitor.value.cpu.systemUsage || 0
  const mem = monitor.value.memory.usagePercent || 0
  const pool = monitor.value.pool.usagePercent || 0
  const peak = Math.max(cpu, mem, pool)
  const score = Math.round(100 - peak * 0.35)
  return Math.max(40, Math.min(100, score))
})

function formatNowClock(): string {
  const d = new Date()
  const hh = String(d.getHours()).padStart(2, '0')
  const mm = String(d.getMinutes()).padStart(2, '0')
  const ss = String(d.getSeconds()).padStart(2, '0')
  return `${hh}:${mm}:${ss}`
}

async function loadTrend(days: number) {
  trendDays.value = days
  trendLoading.value = true
  try {
    trend.value = await fetchActivityTrend(days)
  } catch {
    // 静默容错
  } finally {
    trendLoading.value = false
  }
}

async function loadInboxOnly() {
  try {
    const summary = await fetchMyMessageSummary(6)
    unreadMessages.value = summary.unreadCount || 0
    recentMessages.value = summary.recentItems || []
  } catch {
    // ignore
  }
}

async function loadCockpit(silent = false) {
  if (silent) {
    refreshing.value = true
  } else {
    loading.value = true
  }

  try {
    await userStore.ensureAccessLoaded()

    const tasks: Promise<void>[] = [
      fetchActivityTrend(trendDays.value)
        .then((res) => {
          trend.value = res
        })
        .catch(() => {}),
      loadInboxOnly()
    ]

    if (hasAlertPerm.value) {
      tasks.push(
        fetchSuperviseOverview()
          .then((res) => {
            superviseOverview.value = res
          })
          .catch(() => {
            superviseOverview.value = null
          })
      )
    }

    if (FLOW_ENABLED) {
      tasks.push(
        fetchFlowBadge()
          .then((res) => {
            flowTodoCount.value = res.todoCount || 0
          })
          .catch(() => {
            flowTodoCount.value = 0
          })
      )
    }

    if (hasMonitorPerm.value) {
      tasks.push(
        fetchServerMonitor()
          .then((res) => {
            monitor.value = res
            if (typeof res.server?.onlineSessionCount === 'number') {
              onlineCount.value = res.server.onlineSessionCount
            }
          })
          .catch(() => {
            monitor.value = null
          })
      )
    } else if (hasOnlinePerm.value) {
      tasks.push(
        fetchOnlineUserPage({ pageNum: 1, pageSize: 1 })
          .then((res) => {
            onlineCount.value = res.total || 1
          })
          .catch(() => {})
      )
    }

    if (hasJobPerm.value) {
      tasks.push(
        fetchJobPage({ pageNum: 1, pageSize: 6 })
          .then((res) => {
            jobs.value = res.records || []
          })
          .catch(() => {
            jobs.value = []
          })
      )
    }

    if (hasCdcPerm.value) {
      tasks.push(
        fetchCdcSourcePage({ pageNum: 1, pageSize: 6 })
          .then((res) => {
            cdcSources.value = res.records || []
          })
          .catch(() => {
            cdcSources.value = []
          })
      )
    }

    if (hasOperLogPerm.value) {
      tasks.push(
        fetchOperLogPage({ pageNum: 1, pageSize: 6 })
          .then((res) => {
            operLogs.value = res.records || []
          })
          .catch(() => {
            operLogs.value = []
          })
      )
    }

    await Promise.all(tasks)
    lastUpdatedText.value = formatNowClock()
  } catch (err: unknown) {
    const msg = err instanceof Error ? err.message : '加载运行态势失败'
    if (msg) ElMessage.error(msg)
  } finally {
    loading.value = false
    refreshing.value = false
  }
}

async function handleManualRefresh() {
  await loadCockpit(true)
  ElMessage.success('运行态势已刷新')
}

function goPage(path: string) {
  if (!path) return
  router.push(path)
}

async function handleReadMessage(item: UserMessageRecord) {
  try {
    await markMessageReadApi(item.id)
    item.read = true
    unreadMessages.value = Math.max(0, unreadMessages.value - 1)
    window.dispatchEvent(new CustomEvent('fa:message-updated', { detail: { source: 'home' } }))
  } catch {
    // ignore
  }
}

async function handleReadAllMessages() {
  try {
    await markAllMessagesReadApi()
    recentMessages.value.forEach((m) => (m.read = true))
    unreadMessages.value = 0
    window.dispatchEvent(new CustomEvent('fa:message-updated', { detail: { source: 'home' } }))
    ElMessage.success('消息已全部标为已读')
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '操作失败')
  }
}

function handleMessageEvent(event: Event) {
  const detail = (event as CustomEvent<{ source?: string }>).detail
  if (detail?.source === 'home') return
  loadInboxOnly()
}

onMounted(() => {
  loadCockpit()
  window.addEventListener('fa:message-updated', handleMessageEvent)
  window.addEventListener('fa:notice-updated', handleMessageEvent)
})

onBeforeUnmount(() => {
  window.removeEventListener('fa:message-updated', handleMessageEvent)
  window.removeEventListener('fa:notice-updated', handleMessageEvent)
})
</script>

<template>
  <div v-loading="loading" class="home-cockpit">
    <!-- 顶部极简态势标题条（无冗余头像与重复个人中心入口） -->
    <header class="cockpit-bar">
      <div class="bar-left">
        <h2 class="bar-title">平台运行态势</h2>
        <span class="bar-sub">
          <template v-if="monitor?.jvm?.uptimeText">连续运行 {{ monitor.jvm.uptimeText }}</template>
          <template v-else>实时汇聚系统活跃、预警分布、站内消息与后台任务</template>
        </span>
      </div>
      <div class="bar-right">
        <span v-if="lastUpdatedText" class="bar-time fa-mono">更新于 {{ lastUpdatedText }}</span>
        <el-button :loading="refreshing" @click="handleManualRefresh">
          <el-icon v-if="!refreshing" style="margin-right: 5px"><Refresh /></el-icon>
          <span>刷新态势</span>
        </el-button>
      </div>
    </header>

    <!-- 第一行：4 张动态指标卡 -->
    <HomeCockpitKpis
      :today-logins="trend.todayLogins"
      :today-failed-logins="trend.todayFailedLogins"
      :today-operations="trend.todayOperations"
      :trend-points="trend.points"
      :open-alerts="superviseOverview?.openAlerts || 0"
      :level-stats="superviseOverview?.levelStats || []"
      :has-alert-perm="hasAlertPerm"
      :unread-messages="unreadMessages"
      :flow-enabled="FLOW_ENABLED"
      :flow-todo-count="flowTodoCount"
      :health-score="healthScore"
      :cpu-usage="cpuUsage"
      :memory-usage="memoryUsage"
      :online-count="onlineCount"
      :has-monitor-perm="hasMonitorPerm"
      @navigate="goPage"
    />

    <!-- 第二行：60 / 40 双可视化图表区 -->
    <section class="viz-grid">
      <HomeTrendChart
        :points="trend.points"
        :days="trendDays"
        :loading="trendLoading"
        @change-days="loadTrend"
      />
      <HomeHealthAlertPanel
        :monitor="monitor"
        :level-stats="superviseOverview?.levelStats || []"
        :open-alerts="superviseOverview?.openAlerts || 0"
        :has-monitor-perm="hasMonitorPerm"
        :has-alert-perm="hasAlertPerm"
        @navigate="goPage"
      />
    </section>

    <!-- 第三行：50 / 50 站内消息 + 后台任务与采集运行态 -->
    <section class="bottom-grid">
      <HomeMessagePanel
        :messages="recentMessages"
        :unread-count="unreadMessages"
        @read-message="handleReadMessage"
        @read-all="handleReadAllMessages"
        @jump="goPage"
      />
      <HomeRuntimePanel
        :jobs="jobs"
        :sources="cdcSources"
        :oper-logs="operLogs"
        :has-job-perm="hasJobPerm"
        :has-cdc-perm="hasCdcPerm"
        :has-oper-log-perm="hasOperLogPerm"
        @navigate="goPage"
      />
    </section>
  </div>
</template>

<style lang="scss" scoped>
.home-cockpit {
  width: 100%;
  min-height: 100%;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.cockpit-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px;
}

.bar-left {
  display: flex;
  align-items: baseline;
  flex-wrap: wrap;
  gap: 12px;
}

.bar-title {
  margin: 0;
  font-size: 18px;
  font-weight: 700;
  color: var(--fa-text-primary);
}

.bar-sub {
  font-size: 13px;
  color: var(--fa-text-muted);
}

.bar-right {
  display: inline-flex;
  align-items: center;
  gap: 12px;
}

.bar-time {
  font-size: 12.5px;
  color: var(--fa-text-muted);
}

.viz-grid {
  width: 100%;
  display: grid;
  grid-template-columns: minmax(0, 1.5fr) minmax(340px, 1fr);
  gap: 16px;
  align-items: stretch;
}

.bottom-grid {
  width: 100%;
  flex: 1;
  min-height: 280px;
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
  align-items: stretch;
}

@media (max-width: 1220px) {
  .viz-grid,
  .bottom-grid {
    grid-template-columns: 1fr;
  }
}
</style>
