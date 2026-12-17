<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox, ElNotification } from 'element-plus'
import {
  addAlertWhitelistApi,
  exportSupAlertsExcel,
  fetchAlertLevelList,
  fetchSuperviseOverview,
  fetchSupAlertPage,
  levelBadgeStyle,
  type SupAlertLevelRecord,
  type SupAlertRecord,
  type SuperviseOverview
} from '@/api/supervise'
import SlimPagination from '@/components/common/SlimPagination.vue'
import { useSuperviseStream } from '@/composables/useSuperviseStream'
import { useTablePage } from '@/composables/useTablePage'
import { useTabsStore } from '@/stores/tabs'
import SupAlertDetailDrawer from './components/SupAlertDetailDrawer.vue'
import SupAlertLevelHero from './components/SupAlertLevelHero.vue'
import SupWhitelistDrawer from './components/SupWhitelistDrawer.vue'

const route = useRoute()
const router = useRouter()
const tabsStore = useTabsStore()

const lockedLevelCode = computed(() =>
  String(route.meta.levelCode || route.params.levelCode || '')
    .trim()
    .toUpperCase()
)
const isLevelScoped = computed(() => Boolean(lockedLevelCode.value))

const overview = ref<SuperviseOverview>({
  openAlerts: 0,
  criticalOpenAlerts: 0,
  todayEvents: 0,
  runningSources: 0,
  totalSources: 0,
  activeRules: 0,
  sseClients: 0,
  levelStats: []
})

const levels = ref<SupAlertLevelRecord[]>([])
const exporting = ref(false)
const detailVisible = ref(false)
const activeAlert = ref<SupAlertRecord | null>(null)
const whitelistVisible = ref(false)

const currentLevel = computed<SupAlertLevelRecord | null>(() => {
  if (!lockedLevelCode.value) return null
  return levels.value.find((l) => l.levelCode === lockedLevelCode.value) || null
})

const currentLevelStat = computed(() => {
  if (!lockedLevelCode.value) return null
  return overview.value.levelStats.find((s) => s.levelCode === lockedLevelCode.value) || null
})

const { list, total, loading, query, pageNum, pageSize, loadTable, handleSearch, resetQuery } = useTablePage<
  SupAlertRecord,
  { keyword: string; severity: string; status: string; onlyMine: boolean }
>({
  defaultQuery: () => ({
    keyword: '',
    severity: lockedLevelCode.value || '',
    status: '',
    onlyMine: false
  }),
  fetcher: (q) =>
    fetchSupAlertPage({
      keyword: q.keyword || undefined,
      severity: lockedLevelCode.value || q.severity || undefined,
      status: q.status || undefined,
      onlyMine: !lockedLevelCode.value && q.onlyMine ? true : undefined,
      pageNum: q.pageNum,
      pageSize: q.pageSize
    }),
  errorText: '加载预警台账失败'
})

function resolveLevelDisplay(row: { severity: string; severityName?: string; severityColor?: string }) {
  if (row.severityName && row.severityColor) {
    return { label: row.severityName, color: row.severityColor }
  }
  const hit = levels.value.find((l) => l.levelCode === row.severity)
  if (hit) return { label: hit.levelName, color: hit.colorHex }
  switch (row.severity) {
    case 'RED':
      return { label: '红色预警', color: '#dc2626' }
    case 'ORANGE':
      return { label: '橙色预警', color: '#ea580c' }
    case 'YELLOW':
      return { label: '黄色预警', color: '#ca8a04' }
    default:
      return { label: '蓝色预警', color: '#2563eb' }
  }
}

function statusMeta(s: string) {
  switch (s) {
    case 'PROCESSING':
      return { label: '处理中', type: 'warning' as const }
    case 'RESOLVED':
      return { label: '已整改', type: 'success' as const }
    case 'AUTO_RESOLVED':
      return { label: '自动解除', type: 'success' as const }
    case 'IGNORED':
      return { label: '已忽略', type: 'info' as const }
    default:
      return { label: '待处理', type: 'danger' as const }
  }
}

async function loadMetaAndOverview() {
  try {
    const [ov, lvList] = await Promise.all([
      fetchSuperviseOverview(),
      fetchAlertLevelList().catch(() => [] as SupAlertLevelRecord[])
    ])
    overview.value = ov
    levels.value = lvList
    if (lockedLevelCode.value) {
      const hit = lvList.find((l) => l.levelCode === lockedLevelCode.value)
      if (hit) {
        tabsStore.addTab(route.fullPath, hit.levelName)
        document.title = `${hit.levelName} · SlimAdmin`
      }
    }
  } catch {
    // ignore
  }
}

async function refreshAll() {
  await Promise.all([loadMetaAndOverview(), loadTable()])
}

function selectQuickLevel(code: string) {
  query.severity = code
  handleSearch()
}

function openDetail(row: SupAlertRecord) {
  activeAlert.value = row
  detailVisible.value = true
}

async function handleAddWhitelist(row: SupAlertRecord) {
  try {
    const { value } = await ElMessageBox.prompt(
      `确认将规则「${row.ruleName}」下的主键「${row.pkValue}」加入豁免白名单吗？请输入备注原因：`,
      '加入白名单',
      {
        confirmButtonText: '确认',
        cancelButtonText: '取消',
        inputPlaceholder: '如：已核实属计划内变更'
      }
    )
    await addAlertWhitelistApi(row.id, { reason: value || '已核实属正常变更' })
    ElMessage.success('已加入规则白名单')
    detailVisible.value = false
    await refreshAll()
  } catch {
    // cancel or error
  }
}

async function handleExport() {
  exporting.value = true
  try {
    await exportSupAlertsExcel({
      keyword: query.keyword || undefined,
      severity: lockedLevelCode.value || query.severity || undefined,
      status: query.status || undefined,
      onlyMine: !lockedLevelCode.value && query.onlyMine ? true : undefined
    })
    ElMessage.success('导出文件已开始下载')
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '导出失败')
  } finally {
    exporting.value = false
  }
}

watch(lockedLevelCode, (nextCode) => {
  query.severity = nextCode || ''
  query.onlyMine = false
  pageNum.value = 1
  void refreshAll()
})

const { connected: sseConnected } = useSuperviseStream({
  onCdcEvent: () => {
    overview.value.todayEvents += 1
  },
  onAlert: (incoming) => {
    if (!lockedLevelCode.value || incoming.severity === lockedLevelCode.value) {
      ElNotification({
        title: incoming.title || '收到新的实时数据监督预警',
        message: incoming.summary,
        type: incoming.severity === 'RED' ? 'error' : incoming.severity === 'BLUE' ? 'info' : 'warning',
        duration: 6000
      })
    }
    void refreshAll()
  },
  onAlertResolved: (resolved) => {
    if (!lockedLevelCode.value || resolved.severity === lockedLevelCode.value) {
      ElNotification({
        title: `预警已自动解除：${resolved.ruleName}`,
        message: `${resolved.reason}（共 ${resolved.resolvedCount} 条）`,
        type: 'success',
        duration: 5000
      })
    }
    void refreshAll()
  }
})

onMounted(() => {
  void loadMetaAndOverview()
})
</script>

<template>
  <div class="alert-page">
    <SupAlertLevelHero
      v-if="isLevelScoped"
      :locked-level-code="lockedLevelCode"
      :current-level="currentLevel"
      :current-level-stat="currentLevelStat"
      :sse-connected="sseConnected"
      @go-center="router.push('/sup/center')"
      @go-level-config="router.push('/sup/level')"
    />

    <template v-else>
      <section class="kpi-strip">
        <div class="slim-card kpi-card" :class="{ 'has-alert': overview.openAlerts > 0 }">
          <div class="kpi-label">待处置预警</div>
          <div class="kpi-val slim-mono">{{ overview.openAlerts }}</div>
          <div class="kpi-sub">
            其中红色预警
            <strong class="slim-mono text-danger">{{ overview.criticalOpenAlerts }}</strong>
            条
          </div>
        </div>
        <div class="slim-card kpi-card">
          <div class="kpi-label">今日捕获 CDC 事件</div>
          <div class="kpi-val slim-mono">{{ overview.todayEvents }}</div>
          <div class="kpi-sub">标准化变更流自动归档</div>
        </div>
        <div class="slim-card kpi-card">
          <div class="kpi-label">运行中 CDC 采集源</div>
          <div class="kpi-val slim-mono">{{ overview.runningSources }} / {{ overview.totalSources }}</div>
          <div class="kpi-sub">跨库日志流 / 触发器 / 快照轮询</div>
        </div>
        <div class="slim-card kpi-card">
          <div class="kpi-label">活跃监督规则</div>
          <div class="kpi-val slim-mono">{{ overview.activeRules }}</div>
          <div class="kpi-sub">
            <span class="sse-pill" :class="{ online: sseConnected }">
              <span class="dot" />
              <span>{{ sseConnected ? '实时监听推送中' : '推送重连中' }}</span>
            </span>
          </div>
        </div>
      </section>

      <section v-if="overview.levelStats.length" class="level-strip">
        <button
          type="button"
          class="level-tab-btn"
          :class="{ active: !query.severity }"
          @click="selectQuickLevel('')"
        >
          <span>全部等级</span>
          <span class="tab-badge slim-mono">{{ overview.openAlerts }}</span>
        </button>
        <button
          v-for="st in overview.levelStats"
          :key="st.levelCode"
          type="button"
          class="level-tab-btn"
          :class="{ active: query.severity === st.levelCode }"
          :style="{ '--lv-color': st.colorHex }"
          @click="selectQuickLevel(st.levelCode)"
        >
          <span class="tab-dot" :style="{ background: st.colorHex }" />
          <span>{{ st.levelName }}</span>
          <span class="tab-badge slim-mono">{{ st.openCount }}</span>
          <span v-if="st.overdueCount > 0" class="tab-overdue slim-mono">超时 {{ st.overdueCount }}</span>
        </button>
      </section>
    </template>

    <section class="slim-card filter-card">
      <div class="filter-left">
        <el-input
          v-model="query.keyword"
          placeholder="搜索规则、表名、主键或摘要..."
          clearable
          style="width: 240px"
          @keyup.enter="handleSearch"
        />
        <el-select v-model="query.status" placeholder="处置状态" clearable style="width: 130px">
          <el-option label="待处理" value="OPEN" />
          <el-option label="处理中" value="PROCESSING" />
          <el-option label="已整改" value="RESOLVED" />
          <el-option label="自动解除" value="AUTO_RESOLVED" />
          <el-option label="已忽略" value="IGNORED" />
        </el-select>
        <el-checkbox v-if="!isLevelScoped" v-model="query.onlyMine" @change="handleSearch">
          仅看我分管的等级
        </el-checkbox>
        <el-button type="primary" @click="handleSearch">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
      </div>
      <div class="filter-right">
        <el-button v-if="!isLevelScoped" v-perm="'sup:level:list'" @click="router.push('/sup/level')">
          报警等级配置
        </el-button>
        <el-button @click="whitelistVisible = true">豁免白名单</el-button>
        <el-button v-perm="'sup:alert:list'" :loading="exporting" @click="handleExport">导出</el-button>
        <el-button @click="refreshAll">刷新</el-button>
      </div>
    </section>

    <section class="slim-card table-card">
      <div class="table-head">
        <span class="slim-display-title head-title">
          {{ isLevelScoped ? `${currentLevel?.levelName || lockedLevelCode} 处置台账` : '预警台账' }}
        </span>
        <span class="head-total">共 {{ total }} 条</span>
      </div>
      <div class="table-wrap">
        <el-table v-loading="loading" :data="list" height="100%" style="width: 100%" stripe>
          <el-table-column v-if="!isLevelScoped" label="报警等级" width="118" align="center">
            <template #default="{ row }">
              <span class="lvl-pill" :style="levelBadgeStyle(resolveLevelDisplay(row).color)">
                <span class="pill-dot" :style="{ background: resolveLevelDisplay(row).color }" />
                <span>{{ resolveLevelDisplay(row).label }}</span>
              </span>
            </template>
          </el-table-column>
          <el-table-column prop="ruleName" label="触发规则" min-width="170" show-overflow-tooltip>
            <template #default="{ row }">
              <strong>{{ row.ruleName }}</strong>
            </template>
          </el-table-column>
          <el-table-column label="目标对象" width="180" show-overflow-tooltip>
            <template #default="{ row }">
              <span class="slim-mono">{{ row.tableName }}</span>
              <span v-if="row.pkValue" class="pk-badge slim-mono">#{{ row.pkValue }}</span>
            </template>
          </el-table-column>
          <el-table-column label="动作" width="88" align="center">
            <template #default="{ row }">
              <el-tag
                :type="
                  row.opType === 'DELETE'
                    ? 'danger'
                    : row.opType === 'INSERT'
                      ? 'success'
                      : row.opType === 'SQL'
                        ? 'info'
                        : 'warning'
                "
                effect="light"
              >
                {{ row.opType }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="summary" label="预警摘要" min-width="225" show-overflow-tooltip />
          <el-table-column label="状态与时限" width="145" align="center">
            <template #default="{ row }">
              <div class="status-sla-cell">
                <el-tag :type="statusMeta(row.status).type" effect="light">
                  {{ statusMeta(row.status).label }}
                </el-tag>
                <el-tag v-if="row.overdue" type="danger" effect="dark">已超时</el-tag>
              </div>
            </template>
          </el-table-column>
          <el-table-column prop="createTime" label="触发时间" width="168">
            <template #default="{ row }">
              <span class="slim-mono">{{ row.createTime }}</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="195" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="openDetail(row)">
                {{ row.canHandle === false ? '查看详情' : 'Diff 详情与处置' }}
              </el-button>
              <el-button
                v-if="row.pkValue && row.opType !== 'SQL' && row.canHandle !== false"
                v-perm="'sup:alert:handle'"
                link
                type="info"
                @click="handleAddWhitelist(row)"
              >
                白名单
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
      <div class="table-pager">
        <SlimPagination
          v-model:page-num="pageNum"
          v-model:page-size="pageSize"
          :total="total"
          @change="loadTable"
        />
      </div>
    </section>

    <SupAlertDetailDrawer v-model="detailVisible" :alert="activeAlert" :levels="levels" @saved="refreshAll" />
    <SupWhitelistDrawer v-model="whitelistVisible" />
  </div>
</template>

<style lang="scss" scoped>
.alert-page {
  width: 100%;
  height: 100%;
  min-height: 0;
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.kpi-strip {
  flex-shrink: 0;
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}
.kpi-card {
  padding: 14px 18px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.kpi-card.has-alert {
  border-color: color-mix(in srgb, var(--slim-danger) 40%, var(--slim-border));
}
.kpi-label {
  font-size: 13px;
  color: var(--slim-text-muted);
}
.kpi-val {
  font-size: 26px;
  font-weight: 700;
  color: var(--slim-text-primary);
  line-height: 1.2;
}
.kpi-sub {
  font-size: 12.5px;
  color: var(--slim-text-secondary);
}
.text-danger {
  color: var(--slim-danger);
}
.sse-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12.5px;
  color: var(--slim-text-muted);
}
.sse-pill.online {
  color: var(--slim-success);
}
.sse-pill .dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: currentColor;
}
.level-strip {
  flex-shrink: 0;
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}
.level-tab-btn {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 6px 12px;
  border-radius: var(--slim-radius);
  border: 1px solid var(--slim-border);
  background: var(--slim-bg-surface);
  color: var(--slim-text-primary);
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.15s ease;
}
.level-tab-btn:hover {
  border-color: color-mix(in srgb, var(--lv-color, var(--slim-primary)) 55%, var(--slim-border));
}
.level-tab-btn.active {
  border-color: var(--lv-color, var(--slim-primary));
  background: color-mix(in srgb, var(--lv-color, var(--slim-primary)) 10%, var(--slim-bg-surface));
  color: var(--lv-color, var(--slim-primary));
  font-weight: 600;
}
.tab-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
}
.tab-badge {
  min-width: 20px;
  padding: 0 6px;
  border-radius: 99px;
  background: var(--slim-bg-subtle);
  color: var(--slim-text-secondary);
  font-size: 12px;
  text-align: center;
}
.tab-overdue {
  padding: 0 6px;
  border-radius: 99px;
  background: color-mix(in srgb, #dc2626 14%, transparent);
  color: #dc2626;
  font-size: 11.5px;
}
.filter-card {
  flex-shrink: 0;
  padding: 12px 16px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px;
}
.filter-left,
.filter-right {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}
.table-card {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
.table-head {
  flex-shrink: 0;
  padding: 12px 18px;
  border-bottom: 1px solid var(--slim-border);
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.head-title {
  font-size: 15px;
  font-weight: 700;
}
.head-total {
  font-size: 13px;
  color: var(--slim-text-muted);
}
.table-wrap {
  flex: 1;
  min-height: 0;
  overflow: hidden;
}
.table-pager {
  flex-shrink: 0;
  padding: 10px 16px;
  border-top: 1px solid var(--slim-border);
}
.pk-badge {
  margin-left: 6px;
  font-size: 12px;
  color: var(--slim-text-muted);
}
.lvl-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 2px 9px;
  border-radius: 6px;
  border: 1px solid transparent;
  font-size: 12.5px;
  font-weight: 600;
  white-space: nowrap;
}
.pill-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
}
.status-sla-cell {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 5px;
  flex-wrap: wrap;
}
@media (max-width: 1180px) {
  .kpi-strip {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
