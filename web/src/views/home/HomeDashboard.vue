<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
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

// 趋势、预警、消息、审批、监控与任务状态（未成功加载前保持 null，避免用 0 误导业务判断）
const trend = ref<ActivityTrendSummary | null>(null)
const superviseOverview = ref<SuperviseOverview | null>(null)
const recentMessages = ref<UserMessageRecord[]>([])
const unreadMessages = ref<number | null>(null)
const flowTodoCount = ref<number | null>(null)
const monitor = ref<ServerMonitorSnapshot | null>(null)
const onlineCount = ref<number | null>(null)
const jobs = ref<JobRecord[]>([])
const cdcSources = ref<CdcSourceRecord[]>([])
const operLogs = ref<OperLogRecord[]>([])

type SectionKey = 'trend' | 'inbox' | 'alert' | 'flow' | 'monitor' | 'job' | 'cdc' | 'operLog'

const loadErrors = reactive<Record<SectionKey, boolean>>({
  trend: false,
  inbox: false,
  alert: false,
  flow: false,
  monitor: false,
  job: false,
  cdc: false,
  operLog: false
})

const hasAnyLoadError = computed(() => Object.values(loadErrors).some(Boolean))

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
    loadErrors.trend = false
  } catch (err: unknown) {
    loadErrors.trend = true
    ElMessage.warning(err instanceof Error ? `活跃趋势加载失败：${err.message}` : '活跃趋势加载失败')
  } finally {
    trendLoading.value = false
  }
}

async function loadInboxOnly(): Promise<boolean> {
  try {
    const summary = await fetchMyMessageSummary(6)
    unreadMessages.value = summary.unreadCount ?? 0
    recentMessages.value = summary.recentItems || []
    loadErrors.inbox = false
    return true
  } catch {
    loadErrors.inbox = true
    return false
  }
}

interface CockpitLoadResult {
  total: number
  failedLabels: string[]
}

async function loadCockpit(silent = false): Promise<CockpitLoadResult> {
  if (silent) {
    refreshing.value = true
  } else {
    loading.value = true
  }

  const failedLabels: string[] = []
  let totalTasks = 0

  const track = (key: SectionKey, label: string, runner: () => Promise<void>) => {
    totalTasks += 1
    return runner()
      .then(() => {
        loadErrors[key] = false
      })
      .catch(() => {
        loadErrors[key] = true
        failedLabels.push(label)
      })
  }

  try {
    await userStore.ensureAccessLoaded()

    const tasks: Promise<void>[] = [
      track('trend', '活跃趋势', async () => {
        trend.value = await fetchActivityTrend(trendDays.value)
      }),
      track('inbox', '站内消息', async () => {
        const summary = await fetchMyMessageSummary(6)
        unreadMessages.value = summary.unreadCount ?? 0
        recentMessages.value = summary.recentItems || []
      })
    ]

    if (hasAlertPerm.value) {
      tasks.push(
        track('alert', '待处置预警', async () => {
          superviseOverview.value = await fetchSuperviseOverview()
        })
      )
    } else {
      loadErrors.alert = false
    }

    if (FLOW_ENABLED) {
      tasks.push(
        track('flow', '审批待办', async () => {
          const res = await fetchFlowBadge()
          flowTodoCount.value = res.todoCount ?? 0
        })
      )
    } else {
      loadErrors.flow = false
    }

    if (hasMonitorPerm.value) {
      tasks.push(
        track('monitor', '服务监控', async () => {
          const res = await fetchServerMonitor()
          monitor.value = res
          if (typeof res.server?.onlineSessionCount === 'number') {
            onlineCount.value = res.server.onlineSessionCount
          }
        })
      )
    } else if (hasOnlinePerm.value) {
      tasks.push(
        track('monitor', '在线会话', async () => {
          const res = await fetchOnlineUserPage({ pageNum: 1, pageSize: 1 })
          onlineCount.value = res.total ?? 0
        })
      )
    } else {
      loadErrors.monitor = false
    }

    if (hasJobPerm.value) {
      tasks.push(
        track('job', '定时任务', async () => {
          const res = await fetchJobPage({ pageNum: 1, pageSize: 6 })
          jobs.value = res.records || []
        })
      )
    } else {
      loadErrors.job = false
    }

    if (hasCdcPerm.value) {
      tasks.push(
        track('cdc', '数据采集源', async () => {
          const res = await fetchCdcSourcePage({ pageNum: 1, pageSize: 6 })
          cdcSources.value = res.records || []
        })
      )
    } else {
      loadErrors.cdc = false
    }

    if (hasOperLogPerm.value) {
      tasks.push(
        track('operLog', '操作日志', async () => {
          const res = await fetchOperLogPage({ pageNum: 1, pageSize: 6 })
          operLogs.value = res.records || []
        })
      )
    } else {
      loadErrors.operLog = false
    }

    await Promise.all(tasks)
    if (failedLabels.length < totalTasks) {
      lastUpdatedText.value = formatNowClock()
    }
    if (!silent && failedLabels.length > 0) {
      if (failedLabels.length === totalTasks) {
        ElMessage.error('运行态势加载失败，请检查服务状态后重试')
      } else {
        ElMessage.warning(`部分数据加载失败（${failedLabels.join('、')}）`)
      }
    }
  } catch (err: unknown) {
    const msg = err instanceof Error ? err.message : '加载运行态势失败'
    if (msg) ElMessage.error(msg)
    return { total: totalTasks, failedLabels: failedLabels.length ? failedLabels : ['运行态势'] }
  } finally {
    loading.value = false
    refreshing.value = false
  }
  return { total: totalTasks, failedLabels }
}

async function handleManualRefresh() {
  const res = await loadCockpit(true)
  if (res.failedLabels.length === 0) {
    ElMessage.success('运行态势已刷新')
  } else if (res.total > 0 && res.failedLabels.length === res.total) {
    ElMessage.error('运行态势刷新失败，已保留原数据')
  } else {
    ElMessage.warning(`部分数据刷新失败（${res.failedLabels.join('、')}），已保留原数据`)
  }
}

function goPage(path: string) {
  if (!path) return
  router.push(path)
}

async function handleReadMessage(item: UserMessageRecord) {
  try {
    await markMessageReadApi(item.id)
    item.read = true
    if (unreadMessages.value !== null) {
      unreadMessages.value = Math.max(0, unreadMessages.value - 1)
    }
    window.dispatchEvent(new CustomEvent('slim:message-updated', { detail: { source: 'home' } }))
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '标记已读失败')
  }
}

async function handleReadAllMessages() {
  try {
    await markAllMessagesReadApi()
    recentMessages.value.forEach((m) => (m.read = true))
    unreadMessages.value = 0
    window.dispatchEvent(new CustomEvent('slim:message-updated', { detail: { source: 'home' } }))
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
  window.addEventListener('slim:message-updated', handleMessageEvent)
  window.addEventListener('slim:notice-updated', handleMessageEvent)
})

onBeforeUnmount(() => {
  window.removeEventListener('slim:message-updated', handleMessageEvent)
  window.removeEventListener('slim:notice-updated', handleMessageEvent)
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
        <el-tag v-if="hasAnyLoadError" type="warning" effect="light">部分数据暂不可用</el-tag>
        <span v-if="lastUpdatedText" class="bar-time slim-mono">更新于 {{ lastUpdatedText }}</span>
        <el-button :loading="refreshing" @click="handleManualRefresh">
          <el-icon v-if="!refreshing" style="margin-right: 5px"><Refresh /></el-icon>
          <span>刷新态势</span>
        </el-button>
      </div>
    </header>

    <!-- 第一行：4 张动态指标卡 -->
    <HomeCockpitKpis
      :today-logins="trend ? trend.todayLogins : null"
      :today-failed-logins="trend?.todayFailedLogins || 0"
      :today-operations="trend ? trend.todayOperations : null"
      :trend-points="trend?.points || []"
      :trend-error="loadErrors.trend"
      :open-alerts="superviseOverview ? superviseOverview.openAlerts : null"
      :level-stats="superviseOverview?.levelStats || []"
      :has-alert-perm="hasAlertPerm"
      :alert-error="loadErrors.alert"
      :unread-messages="unreadMessages"
      :inbox-error="loadErrors.inbox"
      :flow-enabled="FLOW_ENABLED"
      :flow-todo-count="flowTodoCount"
      :flow-error="loadErrors.flow"
      :health-score="healthScore"
      :cpu-usage="cpuUsage"
      :memory-usage="memoryUsage"
      :online-count="onlineCount"
      :has-monitor-perm="hasMonitorPerm"
      :monitor-error="loadErrors.monitor"
      @navigate="goPage"
    />

    <!-- 第二行：60 / 40 双可视化图表区 -->
    <section class="viz-grid">
      <HomeTrendChart
        :points="trend?.points || []"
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
        :load-error="loadErrors.inbox"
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
        :job-error="loadErrors.job"
        :cdc-error="loadErrors.cdc"
        :oper-log-error="loadErrors.operLog"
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
  color: var(--slim-text-primary);
}

.bar-sub {
  font-size: 13px;
  color: var(--slim-text-muted);
}

.bar-right {
  display: inline-flex;
  align-items: center;
  gap: 12px;
}

.bar-time {
  font-size: 12.5px;
  color: var(--slim-text-muted);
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
