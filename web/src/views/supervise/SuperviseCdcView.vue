<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { fetchDatasourceOptions, type DatasourceOption } from '@/api/cmpt'
import {
  deleteCdcSourceApi,
  fetchCdcSourcePage,
  pollCdcSourceNowApi,
  toggleCdcSourceStatusApi,
  type CdcSourceRecord
} from '@/api/supervise'
import SlimPageShell from '@/components/common/SlimPageShell.vue'
import { useSuperviseStream } from '@/composables/useSuperviseStream'
import { useTablePage } from '@/composables/useTablePage'
import { useUserStore } from '@/stores/user'
import { CAPTURE_MODES, formatCdcTargetLabel, modeMeta } from './components/cdcMeta'
import SupCdcEventsDrawer from './components/SupCdcEventsDrawer.vue'
import SupCdcHelperDialogs from './components/SupCdcHelperDialogs.vue'
import SupCdcSourceDialog from './components/SupCdcSourceDialog.vue'

const userStore = useUserStore()

const { list, total, loading, query, pageNum, pageSize, loadTable, handleSearch, resetQuery, confirmDelete } =
  useTablePage<CdcSourceRecord, { sourceName: string; captureMode: string }>({
    defaultQuery: () => ({ sourceName: '', captureMode: '' }),
    fetcher: (q) => fetchCdcSourcePage(q),
    errorText: '加载 CDC 采集源失败'
  })

const dsOptions = ref<DatasourceOption[]>([])
const togglingId = ref('')
const pollingId = ref('')

const sourceDialogRef = ref<InstanceType<typeof SupCdcSourceDialog> | null>(null)
const helperDialogsRef = ref<InstanceType<typeof SupCdcHelperDialogs> | null>(null)
const eventsDrawerRef = ref<InstanceType<typeof SupCdcEventsDrawer> | null>(null)

async function loadDsOptions() {
  try {
    dsOptions.value = await fetchDatasourceOptions()
  } catch {
    dsOptions.value = []
  }
}

async function handleToggle(row: CdcSourceRecord, nextVal: boolean) {
  togglingId.value = row.id
  try {
    const updated = await toggleCdcSourceStatusApi(row.id, nextVal)
    Object.assign(row, updated)
    ElMessage.success(updated.enabled ? '采集源已启动' : '采集源已停止')
  } catch (err: unknown) {
    row.enabled = !nextVal
    ElMessage.error(err instanceof Error ? err.message : '切换失败')
    await loadTable()
  } finally {
    togglingId.value = ''
  }
}

async function handlePollNow(row: CdcSourceRecord) {
  pollingId.value = row.id
  try {
    await pollCdcSourceNowApi(row.id)
    ElMessage.success('已触发立即同步')
    await loadTable()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '同步失败')
  } finally {
    pollingId.value = ''
  }
}

const { connected: sseConnected } = useSuperviseStream({
  onCdcEvent: (ev) => {
    const target = list.value.find((s) => s.id === ev.sourceId)
    if (target) {
      target.totalEvents = (target.totalEvents || 0) + 1
      target.lastEventTime = ev.eventTime
    }
    eventsDrawerRef.value?.refreshIfOpen(ev.sourceId)
  }
})

onMounted(() => {
  void loadDsOptions()
})
</script>

<template>
  <SlimPageShell
    v-model:page-num="pageNum"
    v-model:page-size="pageSize"
    title="CDC 采集源"
    :total="total"
    show-pager
    @page-change="loadTable"
  >
    <template #header-extra>
      <span class="sse-chip" :class="{ online: sseConnected }">
        <span class="sse-dot" />
        <span>{{ sseConnected ? '实时推流已连接' : '实时推流重连中' }}</span>
      </span>
    </template>

    <template #filter>
      <el-input
        v-model="query.sourceName"
        placeholder="采集源名称..."
        clearable
        style="width: 190px"
        @keyup.enter="handleSearch"
      />
      <el-select v-model="query.captureMode" placeholder="采集引擎" clearable style="width: 195px">
        <el-option v-for="m in CAPTURE_MODES" :key="m.value" :label="m.label" :value="m.value" />
      </el-select>
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button @click="resetQuery">重置</el-button>
    </template>

    <template #toolbar>
      <el-button @click="eventsDrawerRef?.open(null)">实时事件流</el-button>
      <el-button v-perm="'sup:cdc:edit'" type="primary" @click="sourceDialogRef?.openAdd()">
        + 新增采集源
      </el-button>
    </template>

    <el-table v-loading="loading" :data="list" height="100%" style="width: 100%" stripe>
      <el-table-column prop="sourceName" label="采集源名称" min-width="165" show-overflow-tooltip>
        <template #default="{ row }">
          <div class="name-cell">
            <strong>{{ row.sourceName }}</strong>
            <span class="slim-mono sub-code">{{ row.sourceCode }}</span>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="采集引擎" width="175">
        <template #default="{ row }">
          <el-tag :type="modeMeta(row.captureMode).tagType" effect="light">
            {{ modeMeta(row.captureMode).label }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="监听对象" min-width="180" show-overflow-tooltip>
        <template #default="{ row }">
          <span>{{ formatCdcTargetLabel(row, dsOptions) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="运行状态" width="125" align="center">
        <template #default="{ row }">
          <div class="status-cell">
            <el-switch
              v-model="row.enabled"
              :loading="togglingId === row.id"
              :disabled="!userStore.hasPerm('sup:cdc:edit')"
              @change="(val: string | number | boolean) => handleToggle(row, Boolean(val))"
            />
            <el-tooltip
              v-if="row.runStatus === 'ERROR' && row.lastError"
              :content="row.lastError"
              placement="top"
            >
              <el-tag type="danger" effect="light">异常</el-tag>
            </el-tooltip>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="累计捕获" width="105" align="right">
        <template #default="{ row }">
          <strong class="slim-mono">{{ row.totalEvents }}</strong>
        </template>
      </el-table-column>
      <el-table-column label="最近事件时间" width="170">
        <template #default="{ row }">
          <span v-if="row.lastEventTime" class="slim-mono">{{ row.lastEventTime }}</span>
          <span v-else class="muted-txt">暂无事件</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="315" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="helperDialogsRef?.openDiagnose(row)">诊断</el-button>
          <el-button link type="primary" @click="eventsDrawerRef?.open(row)">事件流</el-button>
          <el-button
            v-if="row.enabled && (row.captureMode === 'PG_TRIGGER' || row.captureMode === 'SNAPSHOT_POLLING')"
            v-perm="'sup:cdc:edit'"
            link
            type="primary"
            :loading="pollingId === row.id"
            @click="handlePollNow(row)"
          >
            立即拉取
          </el-button>
          <el-button link type="primary" @click="helperDialogsRef?.openWebhookGuide(row)">推流指引</el-button>
          <el-button v-perm="'sup:cdc:edit'" link type="primary" @click="sourceDialogRef?.openEdit(row)">
            编辑
          </el-button>
          <el-button
            v-perm="'sup:cdc:edit'"
            link
            type="danger"
            @click="confirmDelete(row.sourceName, () => deleteCdcSourceApi(row.id))"
          >
            删除
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <template #extra>
      <SupCdcSourceDialog ref="sourceDialogRef" :ds-options="dsOptions" @saved="loadTable" />
      <SupCdcHelperDialogs ref="helperDialogsRef" />
      <SupCdcEventsDrawer ref="eventsDrawerRef" />
    </template>
  </SlimPageShell>
</template>

<style lang="scss" scoped>
.sse-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 4px 10px;
  border-radius: 99px;
  font-size: 12.5px;
  background: var(--slim-bg-subtle);
  color: var(--slim-text-muted);
  border: 1px solid var(--slim-border);
}
.sse-chip.online {
  background: var(--slim-success-soft);
  color: var(--slim-success);
  border-color: transparent;
}
.sse-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: currentColor;
}
.name-cell {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.sub-code {
  font-size: 12px;
  color: var(--slim-text-muted);
}
.status-cell {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
}
.muted-txt {
  color: var(--slim-text-muted);
  font-size: 13px;
}
</style>
