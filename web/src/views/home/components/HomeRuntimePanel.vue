<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import type { JobRecord, OperLogRecord } from '@/api/system'
import type { CdcSourceRecord } from '@/api/supervise'
import HomeEmptyIllustration from './HomeEmptyIllustration.vue'

const props = defineProps<{
  jobs: JobRecord[]
  sources: CdcSourceRecord[]
  operLogs: OperLogRecord[]
  hasJobPerm: boolean
  hasCdcPerm: boolean
  hasOperLogPerm: boolean
  jobError?: boolean
  cdcError?: boolean
  operLogError?: boolean
}>()

const emit = defineEmits<{
  navigate: [path: string]
}>()

type RuntimeTab = 'job' | 'cdc' | 'oper'

const availableTabs = computed<Array<{ key: RuntimeTab; label: string }>>(() => {
  const tabs: Array<{ key: RuntimeTab; label: string }> = []
  if (props.hasJobPerm) tabs.push({ key: 'job', label: '定时任务' })
  if (props.hasCdcPerm) tabs.push({ key: 'cdc', label: '数据采集源' })
  if (props.hasOperLogPerm) tabs.push({ key: 'oper', label: '最近操作' })
  return tabs
})

const activeTab = ref<RuntimeTab>('job')

watch(
  availableTabs,
  (tabs) => {
    if (tabs.length && !tabs.some((t) => t.key === activeTab.value)) {
      activeTab.value = tabs[0].key
    }
  },
  { immediate: true }
)

function shortTime(raw?: string): string {
  if (!raw) return '-'
  const s = raw.trim()
  return s.length >= 16 ? s.slice(5, 16) : s
}

function captureModeLabel(mode: string): string {
  if (mode === 'SNAPSHOT_POLLING') return '快照轮询'
  if (mode === 'WEBHOOK') return '事件回调'
  return '实时监听'
}

function runStatusLabel(status: string): string {
  if (status === 'RUNNING') return '运行中'
  if (status === 'ERROR') return '异常'
  return '已停止'
}

function runStatusType(status: string): 'success' | 'danger' | 'info' {
  if (status === 'RUNNING') return 'success'
  if (status === 'ERROR') return 'danger'
  return 'info'
}

function moreLink(): { label: string; path: string } | null {
  if (activeTab.value === 'job' && props.hasJobPerm) return { label: '任务管理', path: '/sys/job' }
  if (activeTab.value === 'cdc' && props.hasCdcPerm) return { label: '采集源管理', path: '/sup/cdc' }
  if (activeTab.value === 'oper' && props.hasOperLogPerm) return { label: '操作日志', path: '/log/oper' }
  return null
}
</script>

<template>
  <div class="slim-card panel">
    <div class="panel-head">
      <div class="head-left">
        <span class="title-bar" />
        <div v-if="availableTabs.length > 1" class="seg-switch">
          <button
            v-for="tab in availableTabs"
            :key="tab.key"
            type="button"
            class="seg-btn"
            :class="{ active: activeTab === tab.key }"
            @click="activeTab = tab.key"
          >
            {{ tab.label }}
          </button>
        </div>
        <h3 v-else>{{ availableTabs[0]?.label || '后台运行态势' }}</h3>
      </div>

      <el-button v-if="moreLink()" link type="primary" @click="emit('navigate', moreLink()!.path)">
        {{ moreLink()!.label }}
      </el-button>
    </div>

    <div class="panel-body">
      <!-- 定时任务 -->
      <template v-if="activeTab === 'job' && hasJobPerm">
        <div v-if="jobs.length" class="status-list">
          <div v-for="job in jobs" :key="job.id" class="status-row" @click="emit('navigate', '/sys/job')">
            <div class="row-main">
              <div class="row-title">{{ job.jobName }}</div>
              <div class="row-sub slim-mono">
                <span>周期：{{ job.cronExpression }}</span>
                <span>·</span>
                <span>上次运行：{{ shortTime(job.lastRunTime) }}</span>
              </div>
            </div>
            <el-tag :type="job.enabled ? 'success' : 'info'" effect="light">
              {{ job.enabled ? '运行中' : '已暂停' }}
            </el-tag>
          </div>
        </div>
        <div v-else class="panel-empty">
          <HomeEmptyIllustration kind="activity-empty" />
          <div class="empty-title">{{ jobError ? '定时任务加载失败' : '暂无定时任务' }}</div>
          <div class="empty-desc">
            {{
              jobError
                ? '当前无法获取定时任务列表，请点击「刷新态势」重试'
                : '可在定时任务管理中配置自动化运维与业务调度'
            }}
          </div>
        </div>
      </template>

      <!-- 数据采集源 -->
      <template v-else-if="activeTab === 'cdc' && hasCdcPerm">
        <div v-if="sources.length" class="status-list">
          <div v-for="src in sources" :key="src.id" class="status-row" @click="emit('navigate', '/sup/cdc')">
            <div class="row-main">
              <div class="row-title">{{ src.sourceName }}</div>
              <div class="row-sub">
                <span>{{ captureModeLabel(src.captureMode) }}</span>
                <span>·</span>
                <span class="slim-mono">累计采集 {{ src.totalEvents || 0 }} 条</span>
              </div>
            </div>
            <el-tag :type="runStatusType(src.runStatus)" effect="light">
              {{ runStatusLabel(src.runStatus) }}
            </el-tag>
          </div>
        </div>
        <div v-else class="panel-empty">
          <HomeEmptyIllustration kind="activity-empty" />
          <div class="empty-title">{{ cdcError ? '数据采集源加载失败' : '暂无数据采集源' }}</div>
          <div class="empty-desc">
            {{
              cdcError
                ? '当前无法获取采集源运行状态，请点击「刷新态势」重试'
                : '前往采集源管理配置监听目标与实时监督规则'
            }}
          </div>
        </div>
      </template>

      <!-- 最近操作 -->
      <template v-else>
        <div v-if="operLogs.length" class="status-list">
          <div
            v-for="log in operLogs"
            :key="log.id"
            class="status-row"
            @click="hasOperLogPerm && emit('navigate', '/log/oper')"
          >
            <div class="row-main">
              <div class="row-title">
                <strong>{{ log.operRealName || log.operUsername }}</strong>
                <span class="oper-action">在「{{ log.module || '系统' }}」执行了 {{ log.action }}</span>
              </div>
              <div class="row-sub slim-mono">
                <span>{{ shortTime(log.operTime) }}</span>
                <span>·</span>
                <span>{{ log.costMs }} ms</span>
              </div>
            </div>
            <el-tag :type="log.status === 1 ? 'success' : 'danger'" effect="light">
              {{ log.status === 1 ? '成功' : '失败' }}
            </el-tag>
          </div>
        </div>
        <div v-else class="panel-empty">
          <HomeEmptyIllustration kind="activity-empty" />
          <div class="empty-title">{{ operLogError ? '操作日志加载失败' : '暂无最近操作记录' }}</div>
          <div class="empty-desc">
            {{
              operLogError
                ? '当前无法获取操作日志，请点击「刷新态势」重试'
                : '系统关键业务操作将在此按时间顺序实时留痕'
            }}
          </div>
        </div>
      </template>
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

.seg-switch {
  display: inline-flex;
  padding: 2px;
  border-radius: var(--slim-radius);
  background: var(--slim-bg-subtle);
  border: 1px solid var(--slim-border);
  gap: 2px;
}

.seg-btn {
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

.panel-body {
  flex: 1;
  min-height: 220px;
  padding: 8px 12px;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
}

.status-list {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.status-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 9px 10px;
  border-radius: var(--slim-radius);
  cursor: pointer;
  transition: background-color 0.14s ease;

  &:hover {
    background: var(--slim-bg-subtle);
  }
}

.row-main {
  flex: 1;
  min-width: 0;
}

.row-title {
  font-size: 13.5px;
  font-weight: 500;
  color: var(--slim-text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.oper-action {
  margin-left: 5px;
  font-weight: 400;
  color: var(--slim-text-secondary);
}

.row-sub {
  margin-top: 3px;
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: var(--slim-text-muted);
}

.panel-empty {
  flex: 1;
  min-height: 190px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  text-align: center;
  padding: 16px;
}

.empty-title {
  margin-top: 8px;
  font-size: 14px;
  font-weight: 600;
  color: var(--slim-text-primary);
}

.empty-desc {
  margin-top: 4px;
  font-size: 12.5px;
  color: var(--slim-text-muted);
}
</style>
