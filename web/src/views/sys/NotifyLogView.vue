<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  cleanNotifyLogsApi,
  deleteNotifyLogApi,
  fetchNotifyLogPage,
  type NotifyLogRecord
} from '@/api/system'
import FaPageShell from '@/components/common/FaPageShell.vue'
import type { TableColumnOption } from '@/components/common/FaTableToolbar.vue'
import { useTablePage } from '@/composables/useTablePage'

const LOG_COLUMNS: TableColumnOption[] = [
  { key: 'title', label: '消息标题', locked: true },
  { key: 'channelName', label: '通知通道' },
  { key: 'category', label: '业务分类' },
  { key: 'recipientSummary', label: '接收人' },
  { key: 'status', label: '发送结果' },
  { key: 'costMs', label: '耗时' },
  { key: 'createTime', label: '发送时间' }
]

const detailVisible = ref(false)
const detailItem = ref<NotifyLogRecord | null>(null)
const cleaning = ref(false)

const { list, total, loading, query, pageNum, pageSize, loadTable, handleSearch, resetQuery, confirmDelete } =
  useTablePage({
    defaultQuery: () => ({ keyword: '', channelCode: '', category: '', status: '' }),
    fetcher: (q) => fetchNotifyLogPage(q),
    errorText: '加载发送日志失败'
  })

function openDetail(row: NotifyLogRecord) {
  detailItem.value = row
  detailVisible.value = true
}

function handleDelete(row: NotifyLogRecord) {
  confirmDelete(row.title, async () => {
    await deleteNotifyLogApi(row.id)
  })
}

async function handleClean() {
  try {
    await ElMessageBox.confirm('确认清空当前筛选状态下的发送日志吗？清空后无法恢复。', '清空日志', {
      confirmButtonText: '确认清空',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }
  cleaning.value = true
  try {
    await cleanNotifyLogsApi(query.status || undefined)
    ElMessage.success('已清空发送日志')
    await loadTable()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '清空失败')
  } finally {
    cleaning.value = false
  }
}

function categoryLabel(cat: string) {
  if (cat === 'FLOW') return '审批待办'
  if (cat === 'SUPERVISE') return '数据预警'
  if (cat === 'NOTICE') return '通知公告'
  return '系统消息'
}

function channelTypeLabel(type: string) {
  if (type === 'WEBHOOK') return '通用回调'
  return '站内信'
}
</script>

<template>
  <FaPageShell
    v-model:page-num="pageNum"
    v-model:page-size="pageSize"
    title="发送日志"
    :total="total"
    show-pager
    storage-key="sys-notify-log"
    :columns="LOG_COLUMNS"
    :refreshing="loading"
    @page-change="loadTable"
    @refresh="loadTable"
  >
    <template #filter>
      <el-input
        v-model="query.keyword"
        placeholder="消息标题或接收人..."
        clearable
        style="width: 210px"
        @keyup.enter="handleSearch"
      />
      <el-select v-model="query.category" placeholder="业务分类" clearable style="width: 135px">
        <el-option label="审批待办" value="FLOW" />
        <el-option label="数据预警" value="SUPERVISE" />
        <el-option label="通知公告" value="NOTICE" />
        <el-option label="系统消息" value="SYSTEM" />
      </el-select>
      <el-select v-model="query.status" placeholder="发送结果" clearable style="width: 130px">
        <el-option label="成功" value="SUCCESS" />
        <el-option label="失败" value="FAILED" />
      </el-select>
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button @click="resetQuery">重置</el-button>
    </template>

    <template #toolbar>
      <el-button
        v-perm="'sys:notify:log:delete'"
        type="danger"
        plain
        :loading="cleaning"
        @click="handleClean"
      >
        清空日志
      </el-button>
    </template>

    <template #default="{ tableSize, isColVisible }">
      <el-table v-loading="loading" :data="list" :size="tableSize" height="100%" style="width: 100%" stripe>
        <el-table-column
          v-if="isColVisible('title')"
          prop="title"
          label="消息标题"
          min-width="240"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">{{ row.title }}</el-button>
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('channelName')" label="通知通道" width="160">
          <template #default="{ row }">
            <span>{{ row.channelName }}</span>
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('category')" label="业务分类" width="115">
          <template #default="{ row }">
            <el-tag effect="light">{{ categoryLabel(row.category) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column
          v-if="isColVisible('recipientSummary')"
          prop="recipientSummary"
          label="接收人"
          min-width="170"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            <span>{{ row.recipientSummary || `共 ${row.recipientCount} 人` }}</span>
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('status')" label="发送结果" width="100">
          <template #default="{ row }">
            <el-tag :type="row.status === 'SUCCESS' ? 'success' : 'danger'" effect="light">
              {{ row.status === 'SUCCESS' ? '成功' : '失败' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('costMs')" label="耗时" width="95">
          <template #default="{ row }">
            <span class="fa-mono">{{ row.costMs }} ms</span>
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('createTime')" prop="createTime" label="发送时间" width="175">
          <template #default="{ row }">
            <span class="fa-mono">{{ row.createTime || '-' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
            <el-button v-perm="'sys:notify:log:delete'" link type="danger" @click="handleDelete(row)">
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </template>

    <template #extra>
      <el-drawer v-model="detailVisible" title="发送日志详情" size="500px">
        <el-descriptions v-if="detailItem" :column="1" border>
          <el-descriptions-item label="消息标题">{{ detailItem.title }}</el-descriptions-item>
          <el-descriptions-item label="通知通道">
            {{ detailItem.channelName }}（{{ channelTypeLabel(detailItem.channelType) }}）
          </el-descriptions-item>
          <el-descriptions-item label="通道编码">
            <span class="fa-mono">{{ detailItem.channelCode }}</span>
          </el-descriptions-item>
          <el-descriptions-item label="业务分类">
            {{ categoryLabel(detailItem.category) }}
          </el-descriptions-item>
          <el-descriptions-item label="接收人数">{{ detailItem.recipientCount }} 人</el-descriptions-item>
          <el-descriptions-item label="接收人摘要">
            {{ detailItem.recipientSummary || '-' }}
          </el-descriptions-item>
          <el-descriptions-item label="发送结果">
            <el-tag :type="detailItem.status === 'SUCCESS' ? 'success' : 'danger'" effect="light">
              {{ detailItem.status === 'SUCCESS' ? '成功' : '失败' }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="耗时">{{ detailItem.costMs }} ms</el-descriptions-item>
          <el-descriptions-item label="发送时间">
            <span class="fa-mono">{{ detailItem.createTime }}</span>
          </el-descriptions-item>
          <el-descriptions-item v-if="detailItem.errorMsg" label="失败原因">
            <span class="err-text">{{ detailItem.errorMsg }}</span>
          </el-descriptions-item>
        </el-descriptions>
        <template #footer>
          <el-button @click="detailVisible = false">取消</el-button>
        </template>
      </el-drawer>
    </template>
  </FaPageShell>
</template>

<style lang="scss" scoped>
.err-text {
  color: #dc2626;
  white-space: pre-wrap;
  word-break: break-word;
}
</style>
