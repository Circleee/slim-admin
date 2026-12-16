<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { useRoute } from 'vue-router'
import {
  fetchFlowCcPage,
  fetchFlowDonePage,
  fetchFlowStartedPage,
  fetchFlowTodoPage,
  markFlowCcReadApi,
  type FlowCenterItem
} from '@/api/flow'
import FlowInstanceDrawer from '@/components/engines/FaFlow/FlowInstanceDrawer.vue'
import FaPageShell from '@/components/common/FaPageShell.vue'
import { useTablePage } from '@/composables/useTablePage'

type CenterMode = 'todo' | 'done' | 'started' | 'cc'

const route = useRoute()
const mode = computed<CenterMode>(() => {
  const m = route.meta?.centerMode
  if (m === 'done' || m === 'started' || m === 'cc') return m
  return 'todo'
})

const pageTitle = computed(() => {
  if (mode.value === 'todo') return '我的待办'
  if (mode.value === 'done') return '我的已办'
  if (mode.value === 'started') return '我发起的'
  return '抄送我的'
})

const { list, total, loading, query, pageNum, pageSize, loadTable, handleSearch, resetQuery } = useTablePage({
  defaultQuery: () => ({ title: '', bizStatus: '', isRead: '' as '' | 'true' | 'false' }),
  fetcher: (q) => {
    if (mode.value === 'done') {
      return fetchFlowDonePage({ title: q.title, pageNum: q.pageNum, pageSize: q.pageSize })
    }
    if (mode.value === 'started') {
      return fetchFlowStartedPage({
        title: q.title,
        bizStatus: q.bizStatus || undefined,
        pageNum: q.pageNum,
        pageSize: q.pageSize
      })
    }
    if (mode.value === 'cc') {
      return fetchFlowCcPage({
        title: q.title,
        isRead: q.isRead === '' ? undefined : q.isRead === 'true',
        pageNum: q.pageNum,
        pageSize: q.pageSize
      })
    }
    return fetchFlowTodoPage({ title: q.title, pageNum: q.pageNum, pageSize: q.pageSize })
  },
  errorText: '加载审批列表失败'
})

watch(mode, () => {
  drawerVisible.value = false
  list.value = []
  total.value = 0
  pageNum.value = 1
  void loadTable()
})

const drawerVisible = ref(false)
const activeInstanceId = ref<string | null>(null)
const activeTaskId = ref<string>()

async function openRow(row: FlowCenterItem) {
  if (mode.value === 'todo' && !row.taskId) {
    ElMessage.warning('该待办已失效，请刷新列表')
    return
  }
  activeTaskId.value = mode.value === 'todo' ? (row.taskId ?? undefined) : undefined
  activeInstanceId.value = row.instanceId
  drawerVisible.value = true
  if (mode.value === 'cc' && row.ccId && !row.isRead) {
    try {
      await markFlowCcReadApi(row.ccId)
      row.isRead = true
    } catch {
      // 忽略标记异常
    }
  }
}

function statusMeta(status: string): {
  label: string
  type: 'primary' | 'success' | 'danger' | 'info' | 'warning'
} {
  switch (status) {
    case 'RUNNING':
      return { label: '审批中', type: 'primary' }
    case 'APPROVED':
      return { label: '已通过', type: 'success' }
    case 'REJECTED':
      return { label: '已拒绝', type: 'danger' }
    case 'CANCELED':
      return { label: '已撤销', type: 'info' }
    case 'TERMINATED':
      return { label: '已终止', type: 'warning' }
    default:
      return { label: status || '-', type: 'info' }
  }
}

function formatSummary(summary: Record<string, unknown> | undefined): string {
  if (!summary) return '-'
  const entries = Object.entries(summary).filter(([, v]) => v !== null && v !== undefined && v !== '')
  if (!entries.length) return '-'
  return entries.map(([k, v]) => `${k}：${v}`).join(' · ')
}
</script>

<template>
  <FaPageShell
    v-model:page-num="pageNum"
    v-model:page-size="pageSize"
    :title="pageTitle"
    :total="total"
    show-pager
    @page-change="loadTable"
  >
    <template #filter>
      <el-input
        v-model="query.title"
        placeholder="流程标题..."
        clearable
        style="width: 220px"
        @keyup.enter="handleSearch"
      />
      <el-select
        v-if="mode === 'started'"
        v-model="query.bizStatus"
        placeholder="审批状态"
        clearable
        style="width: 140px"
      >
        <el-option label="审批中" value="RUNNING" />
        <el-option label="已通过" value="APPROVED" />
        <el-option label="已拒绝" value="REJECTED" />
        <el-option label="已撤销" value="CANCELED" />
      </el-select>
      <el-select
        v-if="mode === 'cc'"
        v-model="query.isRead"
        placeholder="阅读状态"
        clearable
        style="width: 130px"
      >
        <el-option label="未读" value="false" />
        <el-option label="已读" value="true" />
      </el-select>
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button @click="resetQuery">重置</el-button>
    </template>

    <template #toolbar>
      <el-button type="primary" plain @click="loadTable">刷新列表</el-button>
    </template>

    <el-table v-loading="loading" :data="list" height="100%" style="width: 100%" stripe>
      <el-table-column prop="instanceNo" label="流程单号" width="185">
        <template #default="{ row }">
          <span class="fa-mono">{{ row.instanceNo }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="title" label="申请标题" min-width="200" show-overflow-tooltip>
        <template #default="{ row }">
          <div class="title-cell">
            <el-tag v-if="mode === 'cc' && !row.isRead" type="danger" effect="light">未读</el-tag>
            <strong>{{ row.title }}</strong>
          </div>
        </template>
      </el-table-column>
      <el-table-column prop="flowName" label="流程类型" width="145" />
      <el-table-column label="摘要信息" min-width="220" show-overflow-tooltip>
        <template #default="{ row }">
          <span class="summary-text">{{ formatSummary(row.bizSummary) }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="starterName" label="发起人" width="110" />
      <el-table-column prop="nodeName" :label="mode === 'done' ? '办理环节' : '当前环节'" width="140" />
      <el-table-column label="状态" width="96">
        <template #default="{ row }">
          <el-tag :type="statusMeta(row.bizStatus).type" effect="light">
            {{ statusMeta(row.bizStatus).label }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="time" label="时间" width="168">
        <template #default="{ row }">
          <span class="fa-mono">{{ row.time }}</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="110" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openRow(row)">
            {{ mode === 'todo' ? '立即审批' : '查看详情' }}
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <FlowInstanceDrawer
      v-model="drawerVisible"
      :instance-id="activeInstanceId"
      :task-id="activeTaskId"
      @changed="loadTable"
    />
  </FaPageShell>
</template>

<style lang="scss" scoped>
.title-cell {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}
.summary-text {
  color: var(--fa-text-secondary);
}
</style>
