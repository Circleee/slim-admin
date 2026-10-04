<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { fetchDatasourceOptions, type DatasourceOption } from '@/api/cmpt'
import {
  deleteSupRuleApi,
  fetchAlertLevelOptions,
  fetchCdcSourceOptions,
  fetchSupRulePage,
  levelBadgeStyle,
  runSqlRuleNowApi,
  toggleSupRuleStatusApi,
  type CdcSourceRecord,
  type SupAlertLevelRecord,
  type SupRuleRecord
} from '@/api/supervise'
import FaPageShell from '@/components/common/FaPageShell.vue'
import { useTablePage } from '@/composables/useTablePage'
import { useUserStore } from '@/stores/user'
import SupRuleEditDrawer from './components/SupRuleEditDrawer.vue'
import SupRuleSandboxDialog from './components/SupRuleSandboxDialog.vue'

const router = useRouter()
const userStore = useUserStore()

const RULE_TYPES = [
  { value: 'CDC_CONDITION', label: '可视化条件组', tagType: 'primary' },
  { value: 'CDC_EXPR', label: '安全表达式', tagType: 'warning' },
  { value: 'CDC_WINDOW', label: '滑动时间窗', tagType: 'danger' },
  { value: 'SQL_SCHEDULE', label: '定时 SQL 巡检', tagType: 'success' }
] as const

const { list, total, loading, query, pageNum, pageSize, loadTable, handleSearch, resetQuery, confirmDelete } =
  useTablePage<
    SupRuleRecord,
    { ruleName: string; ruleType: string; severity: string; enabled: boolean | undefined }
  >({
    defaultQuery: () => ({ ruleName: '', ruleType: '', severity: '', enabled: undefined }),
    fetcher: (q) => fetchSupRulePage(q),
    errorText: '加载监督规则失败'
  })

const sourceOptions = ref<CdcSourceRecord[]>([])
const dsOptions = ref<DatasourceOption[]>([])
const levelOptions = ref<SupAlertLevelRecord[]>([])
const togglingId = ref('')
const runningSqlId = ref('')

const editDrawerRef = ref<InstanceType<typeof SupRuleEditDrawer> | null>(null)
const sandboxRef = ref<InstanceType<typeof SupRuleSandboxDialog> | null>(null)

function ruleTypeMeta(t: string) {
  return RULE_TYPES.find((x) => x.value === t) || { value: t, label: t, tagType: 'info' }
}

function resolveLevelDisplay(row: { severity: string; severityName?: string; severityColor?: string }) {
  if (row.severityName && row.severityColor) {
    return { label: row.severityName, color: row.severityColor }
  }
  const hit = levelOptions.value.find((lv) => lv.levelCode === row.severity)
  if (hit) return { label: hit.levelName, color: hit.colorHex }
  switch (row.severity) {
    case 'RED':
    case 'CRITICAL':
      return { label: '红色预警', color: '#dc2626' }
    case 'ORANGE':
    case 'WARN':
      return { label: '橙色预警', color: '#ea580c' }
    case 'YELLOW':
      return { label: '黄色预警', color: '#ca8a04' }
    default:
      return { label: '蓝色预警', color: '#2563eb' }
  }
}

async function loadOptions() {
  try {
    const [srcs, dss, lvls] = await Promise.all([
      fetchCdcSourceOptions(),
      fetchDatasourceOptions(),
      fetchAlertLevelOptions().catch(() => [] as SupAlertLevelRecord[])
    ])
    sourceOptions.value = srcs
    dsOptions.value = dss
    levelOptions.value = lvls
  } catch {
    // ignore
  }
}

async function handleToggle(row: SupRuleRecord, nextVal: boolean) {
  togglingId.value = row.id
  try {
    await toggleSupRuleStatusApi(row.id, nextVal)
    row.enabled = nextVal
    ElMessage.success(nextVal ? '规则已热加载启用' : '规则已停用')
  } catch (err: unknown) {
    row.enabled = !nextVal
    ElMessage.error(err instanceof Error ? err.message : '切换失败')
  } finally {
    togglingId.value = ''
  }
}

async function handleRunSql(row: SupRuleRecord) {
  runningSqlId.value = row.id
  try {
    const res = await runSqlRuleNowApi(row.id)
    if (res.matched) {
      ElMessage.warning(`巡检命中异常：${res.renderedSummary}`)
    } else if (res.renderedSummary) {
      ElMessage.success(`巡检完成，未发现异常，${res.renderedSummary}`)
    } else {
      ElMessage.success('巡检完成，未发现异常数据')
    }
    await loadTable()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '巡检执行失败')
  } finally {
    runningSqlId.value = ''
  }
}

onMounted(loadOptions)
</script>

<template>
  <FaPageShell
    v-model:page-num="pageNum"
    v-model:page-size="pageSize"
    title="监督规则"
    :total="total"
    show-pager
    @page-change="loadTable"
  >
    <template #filter>
      <el-input
        v-model="query.ruleName"
        placeholder="规则名称..."
        clearable
        style="width: 190px"
        @keyup.enter="handleSearch"
      />
      <el-select v-model="query.ruleType" placeholder="规则类型" clearable style="width: 165px">
        <el-option v-for="t in RULE_TYPES" :key="t.value" :label="t.label" :value="t.value" />
      </el-select>
      <el-select v-model="query.severity" placeholder="报警等级" clearable style="width: 145px">
        <el-option v-for="lv in levelOptions" :key="lv.levelCode" :label="lv.levelName" :value="lv.levelCode">
          <span class="opt-level">
            <span class="opt-dot" :style="{ background: lv.colorHex }" />
            <span>{{ lv.levelName }}</span>
          </span>
        </el-option>
      </el-select>
      <el-select v-model="query.enabled" placeholder="状态" clearable style="width: 120px">
        <el-option label="已启用" :value="true" />
        <el-option label="已停用" :value="false" />
      </el-select>
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button @click="resetQuery">重置</el-button>
    </template>

    <template #toolbar>
      <el-button v-perm="'sup:level:list'" @click="router.push('/sup/level')">报警等级配置</el-button>
      <el-button v-perm="'sup:rule:edit'" type="primary" @click="editDrawerRef?.openAdd()">
        + 新增规则
      </el-button>
    </template>

    <el-table v-loading="loading" :data="list" height="100%" style="width: 100%" stripe>
      <el-table-column prop="ruleName" label="规则名称" min-width="190" show-overflow-tooltip>
        <template #default="{ row }">
          <div class="name-col">
            <strong>{{ row.ruleName }}</strong>
            <span class="fa-mono sub-code">{{ row.ruleCode }}</span>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="规则类型" width="145">
        <template #default="{ row }">
          <el-tag :type="ruleTypeMeta(row.ruleType).tagType as any" effect="light">
            {{ ruleTypeMeta(row.ruleType).label }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="报警等级" width="120" align="center">
        <template #default="{ row }">
          <span class="lvl-pill" :style="levelBadgeStyle(resolveLevelDisplay(row).color)">
            <span class="pill-dot" :style="{ background: resolveLevelDisplay(row).color }" />
            <span>{{ resolveLevelDisplay(row).label }}</span>
          </span>
        </template>
      </el-table-column>
      <el-table-column label="监听源 / 巡检周期" min-width="175" show-overflow-tooltip>
        <template #default="{ row }">
          <span v-if="row.ruleType === 'SQL_SCHEDULE'" class="fa-mono">
            {{ row.cronExpression || '仅手动触发' }}
          </span>
          <span v-else>{{ row.sourceName || row.sourceId || '-' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="自动解除" width="100" align="center">
        <template #default="{ row }">
          <el-tag v-if="row.autoResolve" type="success" effect="light">已开启</el-tag>
          <el-tag v-else type="info" effect="light">人工处置</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="启用" width="85" align="center">
        <template #default="{ row }">
          <el-switch
            v-model="row.enabled"
            :loading="togglingId === row.id"
            :disabled="!userStore.hasPerm('sup:rule:edit')"
            @change="(val: string | number | boolean) => handleToggle(row, Boolean(val))"
          />
        </template>
      </el-table-column>
      <el-table-column label="累计触发" width="95" align="right">
        <template #default="{ row }">
          <strong class="fa-mono">{{ row.triggerCount }}</strong>
        </template>
      </el-table-column>
      <el-table-column label="最近触发" width="170">
        <template #default="{ row }">
          <span v-if="row.lastTriggerTime" class="fa-mono">{{ row.lastTriggerTime }}</span>
          <span v-else class="muted-txt">尚未触发</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="265" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="sandboxRef?.open(row)">试跑沙箱</el-button>
          <el-button
            v-if="row.ruleType === 'SQL_SCHEDULE'"
            v-perm="'sup:rule:edit'"
            link
            type="primary"
            :loading="runningSqlId === row.id"
            @click="handleRunSql(row)"
          >
            立即巡检
          </el-button>
          <el-button v-perm="'sup:rule:edit'" link type="primary" @click="editDrawerRef?.openEdit(row)">
            编辑
          </el-button>
          <el-button
            v-perm="'sup:rule:edit'"
            link
            type="danger"
            @click="confirmDelete(row.ruleName, () => deleteSupRuleApi(row.id))"
          >
            删除
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <template #extra>
      <SupRuleEditDrawer
        ref="editDrawerRef"
        :source-options="sourceOptions"
        :ds-options="dsOptions"
        :level-options="levelOptions"
        @saved="loadTable"
      />
      <SupRuleSandboxDialog ref="sandboxRef" />
    </template>
  </FaPageShell>
</template>

<style lang="scss" scoped>
.name-col {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.sub-code {
  font-size: 12px;
  color: var(--fa-text-muted);
}
.muted-txt {
  color: var(--fa-text-muted);
  font-size: 13px;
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
.pill-dot,
.opt-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  flex-shrink: 0;
}
.opt-level {
  display: inline-flex;
  align-items: center;
  gap: 7px;
}
</style>
