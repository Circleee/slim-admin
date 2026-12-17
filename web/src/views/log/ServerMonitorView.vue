<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { fetchServerMonitor, type ServerMonitorSnapshot } from '@/api/system'

const loading = ref(false)
const refreshing = ref(false)
const autoRefresh = ref(false)
const snapshot = ref<ServerMonitorSnapshot | null>(null)
let pollTimer: number | null = null

const RING_R = 36
const RING_C = 2 * Math.PI * RING_R

function ringOffset(percent: number): number {
  const safe = Math.max(0, Math.min(100, Number.isFinite(percent) ? percent : 0))
  return RING_C * (1 - safe / 100)
}

function levelTone(percent: number): 'ok' | 'warn' | 'danger' {
  if (percent >= 85) return 'danger'
  if (percent >= 70) return 'warn'
  return 'ok'
}

const cpuPercent = computed(() => {
  const c = snapshot.value?.cpu
  if (!c) return 0
  return c.systemUsage >= 0 ? c.systemUsage : Math.max(0, c.processUsage)
})

const memPercent = computed(() => snapshot.value?.memory.usagePercent ?? 0)
const heapPercent = computed(() => snapshot.value?.jvm.heapUsagePercent ?? 0)
const poolPercent = computed(() => snapshot.value?.pool.usagePercent ?? 0)

async function loadSnapshot(silent = false) {
  if (silent) {
    refreshing.value = true
  } else {
    loading.value = true
  }
  try {
    snapshot.value = await fetchServerMonitor()
  } catch (err: unknown) {
    const msg = err instanceof Error ? err.message : '加载服务监控数据失败'
    if (msg) ElMessage.error(msg)
  } finally {
    loading.value = false
    refreshing.value = false
  }
}

function stopPolling() {
  if (pollTimer !== null) {
    window.clearInterval(pollTimer)
    pollTimer = null
  }
}

function startPolling() {
  stopPolling()
  if (!autoRefresh.value) return
  pollTimer = window.setInterval(() => {
    if (!document.hidden && !refreshing.value) {
      loadSnapshot(true)
    }
  }, 10000)
}

watch(autoRefresh, (val) => {
  if (val) {
    startPolling()
  } else {
    stopPolling()
  }
})

onMounted(() => {
  loadSnapshot()
})

onBeforeUnmount(() => {
  stopPolling()
})
</script>

<template>
  <div v-loading="loading" class="monitor-page">
    <!-- 顶部状态与控制栏 -->
    <section class="slim-card monitor-header">
      <div class="header-left">
        <div class="title-row">
          <span class="title-bar" />
          <h2>服务运行监控</h2>
          <span class="live-chip">
            <span class="live-dot" />
            <span>运行正常</span>
          </span>
        </div>
        <div v-if="snapshot" class="header-meta slim-mono">
          <span>主机：{{ snapshot.server.hostName }}（{{ snapshot.server.hostIp }}）</span>
          <span class="sep">·</span>
          <span>连续运行：{{ snapshot.jvm.uptimeText }}</span>
          <span class="sep">·</span>
          <span>采集时间：{{ snapshot.server.serverTime }}</span>
        </div>
      </div>

      <div class="header-actions">
        <div class="auto-switch">
          <span class="auto-label">每 10 秒自动刷新</span>
          <el-switch v-model="autoRefresh" />
        </div>
        <el-button type="primary" :loading="refreshing" @click="loadSnapshot(true)">
          <el-icon v-if="!refreshing" style="margin-right: 6px"><Refresh /></el-icon>
          <span>刷新数据</span>
        </el-button>
      </div>
    </section>

    <!-- 四列核心负载环形指标卡 -->
    <section v-if="snapshot" class="gauge-grid">
      <div class="slim-card gauge-card">
        <div class="gauge-body">
          <div class="ring-wrap" :class="`tone-${levelTone(cpuPercent)}`">
            <svg viewBox="0 0 88 88">
              <circle cx="44" cy="44" :r="RING_R" class="ring-track" />
              <circle
                cx="44"
                cy="44"
                :r="RING_R"
                class="ring-fill"
                :stroke-dasharray="RING_C"
                :stroke-dashoffset="ringOffset(cpuPercent)"
                transform="rotate(-90 44 44)"
              />
            </svg>
            <div class="ring-value slim-mono">
              {{ snapshot.cpu.systemUsage >= 0 ? `${snapshot.cpu.systemUsage}%` : '-' }}
            </div>
          </div>
          <div class="gauge-info">
            <div class="gauge-title">CPU 使用率</div>
            <div class="gauge-sub">
              逻辑核心
              <strong class="slim-mono">{{ snapshot.cpu.processors }}</strong>
              核
            </div>
            <div class="gauge-sub">
              当前服务
              <strong class="slim-mono">
                {{ snapshot.cpu.processUsage >= 0 ? `${snapshot.cpu.processUsage}%` : '-' }}
              </strong>
            </div>
          </div>
        </div>
      </div>

      <div class="slim-card gauge-card">
        <div class="gauge-body">
          <div class="ring-wrap" :class="`tone-${levelTone(memPercent)}`">
            <svg viewBox="0 0 88 88">
              <circle cx="44" cy="44" :r="RING_R" class="ring-track" />
              <circle
                cx="44"
                cy="44"
                :r="RING_R"
                class="ring-fill"
                :stroke-dasharray="RING_C"
                :stroke-dashoffset="ringOffset(memPercent)"
                transform="rotate(-90 44 44)"
              />
            </svg>
            <div class="ring-value slim-mono">{{ memPercent }}%</div>
          </div>
          <div class="gauge-info">
            <div class="gauge-title">系统物理内存</div>
            <div class="gauge-sub">
              已用
              <strong class="slim-mono">{{ snapshot.memory.usedGb }} GB</strong>
            </div>
            <div class="gauge-sub">
              总计
              <strong class="slim-mono">{{ snapshot.memory.totalGb }} GB</strong>
              （余 {{ snapshot.memory.freeGb }} GB）
            </div>
          </div>
        </div>
      </div>

      <div class="slim-card gauge-card">
        <div class="gauge-body">
          <div class="ring-wrap" :class="`tone-${levelTone(heapPercent)}`">
            <svg viewBox="0 0 88 88">
              <circle cx="44" cy="44" :r="RING_R" class="ring-track" />
              <circle
                cx="44"
                cy="44"
                :r="RING_R"
                class="ring-fill"
                :stroke-dasharray="RING_C"
                :stroke-dashoffset="ringOffset(heapPercent)"
                transform="rotate(-90 44 44)"
              />
            </svg>
            <div class="ring-value slim-mono">{{ heapPercent }}%</div>
          </div>
          <div class="gauge-info">
            <div class="gauge-title">服务堆内存</div>
            <div class="gauge-sub">
              已用
              <strong class="slim-mono">{{ snapshot.jvm.heapUsedMb }} MB</strong>
            </div>
            <div class="gauge-sub">
              上限
              <strong class="slim-mono">{{ snapshot.jvm.heapMaxMb }} MB</strong>
              （已分配 {{ snapshot.jvm.heapCommittedMb }} MB）
            </div>
          </div>
        </div>
      </div>

      <div class="slim-card gauge-card">
        <div class="gauge-body">
          <div class="ring-wrap" :class="`tone-${levelTone(poolPercent)}`">
            <svg viewBox="0 0 88 88">
              <circle cx="44" cy="44" :r="RING_R" class="ring-track" />
              <circle
                cx="44"
                cy="44"
                :r="RING_R"
                class="ring-fill"
                :stroke-dasharray="RING_C"
                :stroke-dashoffset="ringOffset(poolPercent)"
                transform="rotate(-90 44 44)"
              />
            </svg>
            <div class="ring-value slim-mono">
              {{ snapshot.pool.activeConnections }}/{{ snapshot.pool.maxPoolSize }}
            </div>
          </div>
          <div class="gauge-info">
            <div class="gauge-title">数据库连接池</div>
            <div class="gauge-sub">
              空闲
              <strong class="slim-mono">{{ snapshot.pool.idleConnections }}</strong>
              · 总连接
              <strong class="slim-mono">{{ snapshot.pool.totalConnections }}</strong>
            </div>
            <div class="gauge-sub">
              等待线程
              <strong class="slim-mono" :class="{ 'text-danger': snapshot.pool.threadsAwaiting > 0 }">
                {{ snapshot.pool.threadsAwaiting }}
              </strong>
            </div>
          </div>
        </div>
      </div>
    </section>

    <!-- 详细运行环境与磁盘/连接池双栏 -->
    <section v-if="snapshot" class="detail-grid">
      <div class="slim-card panel">
        <div class="panel-header">
          <span class="title-bar" />
          <h3>运行环境与资源明细</h3>
        </div>
        <div class="kv-grid">
          <div class="kv-item">
            <span class="kv-label">服务器主机</span>
            <span class="kv-val slim-mono">
              {{ snapshot.server.hostName }}（{{ snapshot.server.hostIp }}）
            </span>
          </div>
          <div class="kv-item">
            <span class="kv-label">操作系统</span>
            <span class="kv-val">
              {{ snapshot.server.osName }} {{ snapshot.server.osVersion }}（{{ snapshot.server.osArch }}）
            </span>
          </div>
          <div class="kv-item">
            <span class="kv-label">运行环境版本</span>
            <span class="kv-val slim-mono">
              Java {{ snapshot.jvm.javaVersion }} · {{ snapshot.jvm.vmName }}
            </span>
          </div>
          <div class="kv-item">
            <span class="kv-label">启动时间</span>
            <span class="kv-val slim-mono">{{ snapshot.jvm.startTime }}</span>
          </div>
          <div class="kv-item">
            <span class="kv-label">连续运行时长</span>
            <span class="kv-val slim-mono">{{ snapshot.jvm.uptimeText }}</span>
          </div>
          <div class="kv-item">
            <span class="kv-label">活跃 / 峰值线程</span>
            <span class="kv-val slim-mono">
              {{ snapshot.jvm.threadCount }}（守护 {{ snapshot.jvm.daemonThreadCount }}） / 峰值
              {{ snapshot.jvm.peakThreadCount }}
            </span>
          </div>
          <div class="kv-item">
            <span class="kv-label">非堆内存占用</span>
            <span class="kv-val slim-mono">
              {{ snapshot.jvm.nonHeapUsedMb }} MB / 已分配 {{ snapshot.jvm.nonHeapCommittedMb }} MB
            </span>
          </div>
          <div class="kv-item">
            <span class="kv-label">垃圾回收累计</span>
            <span class="kv-val slim-mono">
              {{ snapshot.jvm.gcCount }} 次 · 耗时 {{ snapshot.jvm.gcTimeMs }} ms
            </span>
          </div>
          <div class="kv-item">
            <span class="kv-label">系统平均负载</span>
            <span class="kv-val slim-mono">
              {{ snapshot.cpu.loadAverage >= 0 ? snapshot.cpu.loadAverage : '当前系统暂不统计' }}
            </span>
          </div>
          <div class="kv-item">
            <span class="kv-label">当前在线会话</span>
            <span class="kv-val slim-mono">{{ snapshot.server.onlineSessionCount }} 个</span>
          </div>
          <div class="kv-item kv-full">
            <span class="kv-label">工作目录</span>
            <span class="kv-val slim-mono break-all">{{ snapshot.server.workDir }}</span>
          </div>
        </div>
      </div>

      <div class="slim-card panel">
        <div class="panel-header">
          <span class="title-bar" />
          <h3>存储空间与连接池状态</h3>
        </div>
        <div class="right-body">
          <div class="pool-summary">
            <div class="pool-chip">
              <span class="pool-k">连接池名称</span>
              <strong class="pool-v slim-mono">{{ snapshot.pool.poolName }}</strong>
            </div>
            <div class="pool-chip">
              <span class="pool-k">活跃 / 空闲</span>
              <strong class="pool-v slim-mono">
                {{ snapshot.pool.activeConnections }} / {{ snapshot.pool.idleConnections }}
              </strong>
            </div>
            <div class="pool-chip">
              <span class="pool-k">最小空闲 / 上限</span>
              <strong class="pool-v slim-mono">
                {{ snapshot.pool.minIdle }} / {{ snapshot.pool.maxPoolSize }}
              </strong>
            </div>
          </div>

          <div class="disk-section-title">磁盘分区使用情况</div>
          <div v-if="snapshot.disks.length" class="disk-list">
            <div v-for="disk in snapshot.disks" :key="disk.path" class="disk-row">
              <div class="disk-head">
                <strong class="disk-path slim-mono">{{ disk.path }}</strong>
                <span class="disk-nums slim-mono">
                  已用 {{ disk.usedGb }} GB / 总计 {{ disk.totalGb }} GB（余 {{ disk.freeGb }} GB）
                </span>
                <span class="disk-pct slim-mono" :class="`text-${levelTone(disk.usagePercent)}`">
                  {{ disk.usagePercent }}%
                </span>
              </div>
              <div class="disk-track">
                <div
                  class="disk-bar"
                  :class="`bar-${levelTone(disk.usagePercent)}`"
                  :style="{ width: `${Math.min(100, disk.usagePercent)}%` }"
                />
              </div>
            </div>
          </div>
          <div v-else class="empty-tip">暂无可用磁盘分区信息</div>
        </div>
      </div>
    </section>
  </div>
</template>

<style lang="scss" scoped>
.monitor-page {
  width: 100%;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.monitor-header {
  padding: 16px 22px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 14px;
}
.title-row {
  display: flex;
  align-items: center;
  gap: 10px;
}
.title-bar {
  width: 3px;
  height: 16px;
  border-radius: 2px;
  background: var(--slim-primary);
}
.title-row h2 {
  margin: 0;
  font-size: 16.5px;
  font-weight: 700;
  color: var(--slim-text-primary);
}
.live-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 2px 10px;
  border-radius: 99px;
  background: var(--slim-success-soft);
  color: var(--slim-success);
  font-size: 12px;
  font-weight: 500;
}
.live-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--slim-success);
}
.header-meta {
  margin-top: 6px;
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  font-size: 12.5px;
  color: var(--slim-text-muted);
}
.sep {
  color: var(--slim-border-strong);
}
.header-actions {
  display: flex;
  align-items: center;
  gap: 14px;
}
.auto-switch {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}
.auto-label {
  font-size: 13px;
  color: var(--slim-text-secondary);
}

/* 四列环形指标卡 */
.gauge-grid {
  width: 100%;
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
}
.gauge-card {
  padding: 18px 20px;
}
.gauge-body {
  display: flex;
  align-items: center;
  gap: 16px;
}
.ring-wrap {
  position: relative;
  width: 82px;
  height: 82px;
  flex-shrink: 0;
}
.ring-wrap svg {
  width: 100%;
  height: 100%;
  display: block;
}
.ring-track {
  fill: none;
  stroke: var(--slim-bg-subtle);
  stroke-width: 7;
}
.ring-fill {
  fill: none;
  stroke-width: 7;
  stroke-linecap: round;
  transition:
    stroke-dashoffset 0.55s cubic-bezier(0.22, 1, 0.36, 1),
    stroke 0.25s ease;
}
.tone-ok .ring-fill {
  stroke: var(--slim-primary);
}
.tone-warn .ring-fill {
  stroke: var(--slim-warning);
}
.tone-danger .ring-fill {
  stroke: var(--slim-danger);
}
.ring-value {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 15px;
  font-weight: 700;
  color: var(--slim-text-primary);
}
.gauge-info {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 5px;
}
.gauge-title {
  font-size: 15px;
  font-weight: 700;
  color: var(--slim-text-primary);
}
.gauge-sub {
  font-size: 12.5px;
  color: var(--slim-text-secondary);
  line-height: 1.4;
}

/* 详情双栏 */
.detail-grid {
  width: 100%;
  display: grid;
  grid-template-columns: minmax(0, 1.15fr) minmax(0, 1fr);
  gap: 16px;
  align-items: stretch;
}
.panel {
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
.panel-header {
  padding: 14px 18px;
  border-bottom: 1px solid var(--slim-border);
  display: flex;
  align-items: center;
  gap: 10px;
}
.panel-header h3 {
  margin: 0;
  font-size: 15px;
  font-weight: 700;
  color: var(--slim-text-primary);
}
.kv-grid {
  padding: 14px 18px 18px;
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px 18px;
}
.kv-item {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 10px 12px;
  border-radius: var(--slim-radius);
  background: var(--slim-bg-subtle);
  border: 1px solid var(--slim-border);
}
.kv-full {
  grid-column: 1 / -1;
}
.kv-label {
  font-size: 12px;
  color: var(--slim-text-muted);
}
.kv-val {
  font-size: 13.5px;
  font-weight: 500;
  color: var(--slim-text-primary);
}
.break-all {
  word-break: break-all;
}

.right-body {
  padding: 16px 18px 18px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.pool-summary {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px;
}
.pool-chip {
  padding: 10px 12px;
  border-radius: var(--slim-radius);
  background: var(--slim-bg-subtle);
  border: 1px solid var(--slim-border);
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.pool-k {
  font-size: 12px;
  color: var(--slim-text-muted);
}
.pool-v {
  font-size: 14px;
  color: var(--slim-text-primary);
}

.disk-section-title {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--slim-text-secondary);
}
.disk-list {
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.disk-row {
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.disk-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  font-size: 13px;
}
.disk-path {
  color: var(--slim-text-primary);
}
.disk-nums {
  flex: 1;
  text-align: right;
  font-size: 12.5px;
  color: var(--slim-text-muted);
}
.disk-pct {
  min-width: 46px;
  text-align: right;
  font-weight: 600;
}
.disk-track {
  width: 100%;
  height: 7px;
  border-radius: 99px;
  background: var(--slim-bg-subtle);
  overflow: hidden;
}
.disk-bar {
  height: 100%;
  border-radius: 99px;
  transition: width 0.45s cubic-bezier(0.22, 1, 0.36, 1);
}
.bar-ok {
  background: var(--slim-primary);
}
.bar-warn {
  background: var(--slim-warning);
}
.bar-danger {
  background: var(--slim-danger);
}
.text-ok {
  color: var(--slim-primary);
}
.text-warn {
  color: var(--slim-warning);
}
.text-danger {
  color: var(--slim-danger);
}
.empty-tip {
  padding: 24px 0;
  text-align: center;
  color: var(--slim-text-muted);
  font-size: 13.5px;
}

@media (max-width: 1260px) {
  .gauge-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .detail-grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 720px) {
  .gauge-grid,
  .kv-grid,
  .pool-summary {
    grid-template-columns: 1fr;
  }
}
</style>
