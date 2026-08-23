<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  cleanOperLogsApi,
  deleteOperLogApi,
  exportOperLogsExcel,
  fetchOperLogPage,
  type OperLogRecord
} from '@/api/system'
import FaPageShell from '@/components/common/FaPageShell.vue'
import type { TableColumnOption } from '@/components/common/FaTableToolbar.vue'
import { useTablePage } from '@/composables/useTablePage'

const OPER_LOG_COLUMNS: TableColumnOption[] = [
  { key: 'module', label: '业务模块', locked: true },
  { key: 'action', label: '操作动作', locked: true },
  { key: 'requestUrl', label: '请求地址' },
  { key: 'operUser', label: '操作人' },
  { key: 'operIp', label: '客户端地址' },
  { key: 'status', label: '状态' },
  { key: 'costMs', label: '耗时' },
  { key: 'operTime', label: '操作时间' }
]

const detailVisible = ref(false)
const activeRow = ref<OperLogRecord | null>(null)
const exporting = ref(false)

const { list, total, loading, query, pageNum, pageSize, loadTable, handleSearch, resetQuery, confirmDelete } =
  useTablePage({
    defaultQuery: () => ({ module: '', operUsername: '', status: '' as '' | '1' | '0' }),
    fetcher: (q) =>
      fetchOperLogPage({
        module: q.module,
        operUsername: q.operUsername,
        status: q.status === '' ? undefined : Number(q.status),
        pageNum: q.pageNum,
        pageSize: q.pageSize
      }),
    errorText: '加载操作日志失败'
  })

function openDetail(row: OperLogRecord) {
  activeRow.value = row
  detailVisible.value = true
}

function handleDelete(row: OperLogRecord) {
  confirmDelete(`${row.module} · ${row.action}`, () => deleteOperLogApi(row.id))
}

async function handleClean() {
  try {
    await ElMessageBox.confirm('确认清空全部操作日志吗？该操作不可恢复。', '清空确认', {
      confirmButtonText: '确认清空',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }
  try {
    await cleanOperLogsApi()
    ElMessage.success('操作日志已清空')
    await loadTable()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '清空失败')
  }
}

async function handleExport() {
  exporting.value = true
  try {
    await exportOperLogsExcel({
      module: query.module || undefined,
      operUsername: query.operUsername || undefined,
      status: query.status === '' ? undefined : Number(query.status)
    })
    ElMessage.success('导出文件已开始下载')
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '导出失败')
  } finally {
    exporting.value = false
  }
}
</script>

<template>
  <FaPageShell
    v-model:page-num="pageNum"
    v-model:page-size="pageSize"
    title="操作日志"
    :total="total"
    show-pager
    storage-key="log-oper"
    :columns="OPER_LOG_COLUMNS"
    :refreshing="loading"
    @page-change="loadTable"
    @refresh="loadTable"
  >
    <template #filter>
      <el-input
        v-model="query.module"
        placeholder="业务模块..."
        clearable
        style="width: 170px"
        @keyup.enter="handleSearch"
      />
      <el-input
        v-model="query.operUsername"
        placeholder="操作账号..."
        clearable
        style="width: 170px"
        @keyup.enter="handleSearch"
      />
      <el-select v-model="query.status" placeholder="执行状态" clearable style="width: 130px">
        <el-option label="成功" value="1" />
        <el-option label="失败" value="0" />
      </el-select>
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button @click="resetQuery">重置</el-button>
    </template>

    <template #toolbar>
      <el-button v-perm="'sys:operlog:list'" :loading="exporting" @click="handleExport">导出</el-button>
      <el-button v-perm="'sys:operlog:delete'" type="danger" plain @click="handleClean">清空日志</el-button>
    </template>

    <template #default="{ tableSize, isColVisible }">
      <el-table v-loading="loading" :data="list" :size="tableSize" height="100%" style="width: 100%" stripe>
        <el-table-column v-if="isColVisible('module')" prop="module" label="业务模块" width="120" />
        <el-table-column v-if="isColVisible('action')" prop="action" label="操作动作" width="130" />
        <el-table-column
          v-if="isColVisible('requestUrl')"
          label="请求地址"
          min-width="200"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            <el-tag type="info" effect="light" style="margin-right: 6px">{{ row.httpMethod }}</el-tag>
            <span class="fa-mono">{{ row.requestUrl }}</span>
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('operUser')" label="操作人" width="140">
          <template #default="{ row }">
            <span>{{ row.operRealName || row.operUsername || '-' }}</span>
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('operIp')" prop="operIp" label="客户端地址" width="135">
          <template #default="{ row }">
            <span class="fa-mono">{{ row.operIp || '-' }}</span>
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('status')" label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'danger'" effect="light">
              {{ row.status === 1 ? '成功' : '失败' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('costMs')" label="耗时" width="95">
          <template #default="{ row }">
            <span class="fa-mono">{{ row.costMs }} ms</span>
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('operTime')" prop="operTime" label="操作时间" width="170">
          <template #default="{ row }">
            <span class="fa-mono">{{ row.operTime }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="130" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
            <el-button v-perm="'sys:operlog:delete'" link type="danger" @click="handleDelete(row)">
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </template>

    <template #extra>
      <el-drawer v-model="detailVisible" title="操作日志详情" size="520px">
        <el-descriptions v-if="activeRow" :column="1" border>
          <el-descriptions-item label="业务模块">
            {{ activeRow.module }} · {{ activeRow.action }}
          </el-descriptions-item>
          <el-descriptions-item label="请求方式">
            {{ activeRow.httpMethod }} {{ activeRow.requestUrl }}
          </el-descriptions-item>
          <el-descriptions-item label="处理方法">{{ activeRow.method }}</el-descriptions-item>
          <el-descriptions-item label="操作人员">
            {{ activeRow.operRealName }} ({{ activeRow.operUsername }}) / {{ activeRow.operOrgName || '-' }}
          </el-descriptions-item>
          <el-descriptions-item label="客户端地址">{{ activeRow.operIp }}</el-descriptions-item>
          <el-descriptions-item label="执行耗时">{{ activeRow.costMs }} ms</el-descriptions-item>
          <el-descriptions-item label="请求参数">
            <pre class="log-pre">{{ activeRow.requestParams || '-' }}</pre>
          </el-descriptions-item>
          <el-descriptions-item label="响应摘要">
            <pre class="log-pre">{{ activeRow.responseSummary || '-' }}</pre>
          </el-descriptions-item>
          <el-descriptions-item v-if="activeRow.errorMsg" label="异常信息">
            <pre class="log-pre err">{{ activeRow.errorMsg }}</pre>
          </el-descriptions-item>
        </el-descriptions>
      </el-drawer>
    </template>
  </FaPageShell>
</template>

<style lang="scss" scoped>
.log-pre {
  margin: 0;
  white-space: pre-wrap;
  word-break: break-all;
  font-size: 12.5px;
  max-height: 180px;
  overflow: auto;
}
.log-pre.err {
  color: var(--el-color-danger);
}
</style>
