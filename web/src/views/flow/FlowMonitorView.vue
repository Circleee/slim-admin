<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  adminReassignTaskApi,
  adminTerminateInstanceApi,
  fetchAdminInstancePage,
  type FlowCenterItem
} from '@/api/flow'
import SlimDialogPicker from '@/components/common/SlimDialogPicker.vue'
import FlowInstanceDrawer from '@/components/engines/SlimFlow/FlowInstanceDrawer.vue'
import SlimPageShell from '@/components/common/SlimPageShell.vue'
import { useTablePage } from '@/composables/useTablePage'

const { list, total, loading, query, pageNum, pageSize, loadTable, handleSearch, resetQuery } = useTablePage({
  defaultQuery: () => ({ title: '', starterName: '', bizStatus: '' }),
  fetcher: (q) =>
    fetchAdminInstancePage({
      title: q.title,
      starterName: q.starterName,
      bizStatus: q.bizStatus || undefined,
      pageNum: q.pageNum,
      pageSize: q.pageSize
    }),
  errorText: '加载流程实例监控失败'
})

const drawerVisible = ref(false)
const activeInstanceId = ref<string | null>(null)

const reassignDialog = ref(false)
const reassignTaskId = ref<string | null>(null)
const reassignUserIds = ref<string[]>([])
const reassignReason = ref('')
const operating = ref(false)

function openDetail(row: FlowCenterItem) {
  activeInstanceId.value = row.instanceId
  drawerVisible.value = true
}

function openReassign(row: FlowCenterItem) {
  if (!row.taskId) return
  reassignTaskId.value = row.taskId
  reassignUserIds.value = []
  reassignReason.value = ''
  reassignDialog.value = true
}

async function submitReassign() {
  if (!reassignTaskId.value || !reassignUserIds.value.length) {
    ElMessage.warning('请选择新的审批人')
    return
  }
  operating.value = true
  try {
    await adminReassignTaskApi(reassignTaskId.value, reassignUserIds.value, reassignReason.value.trim())
    ElMessage.success('审批人已调整')
    reassignDialog.value = false
    await loadTable()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '调整失败')
  } finally {
    operating.value = false
  }
}

async function handleTerminate(row: FlowCenterItem) {
  try {
    const { value } = await ElMessageBox.prompt(
      `确认强制终止流程「${row.title}」吗？请输入原因：`,
      '终止流程',
      {
        confirmButtonText: '确认终止',
        cancelButtonText: '取消',
        inputPlaceholder: '运维终止原因（可选）'
      }
    )
    await adminTerminateInstanceApi(row.instanceId, value || '')
    ElMessage.success('流程已终止')
    await loadTable()
  } catch (err: unknown) {
    if (err !== 'cancel' && err !== 'close') {
      ElMessage.error(err instanceof Error ? err.message : '终止失败')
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
</script>

<template>
  <SlimPageShell
    v-model:page-num="pageNum"
    v-model:page-size="pageSize"
    title="流程实例监控"
    :total="total"
    show-pager
    @page-change="loadTable"
  >
    <template #filter>
      <el-input
        v-model="query.title"
        placeholder="流程标题..."
        clearable
        style="width: 200px"
        @keyup.enter="handleSearch"
      />
      <el-input
        v-model="query.starterName"
        placeholder="发起人姓名..."
        clearable
        style="width: 150px"
        @keyup.enter="handleSearch"
      />
      <el-select v-model="query.bizStatus" placeholder="全部状态" clearable style="width: 130px">
        <el-option label="审批中" value="RUNNING" />
        <el-option label="已通过" value="APPROVED" />
        <el-option label="已拒绝" value="REJECTED" />
        <el-option label="已撤销" value="CANCELED" />
        <el-option label="已终止" value="TERMINATED" />
      </el-select>
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button @click="resetQuery">重置</el-button>
    </template>

    <template #toolbar>
      <el-button type="primary" plain @click="loadTable">刷新监控</el-button>
    </template>

    <el-table v-loading="loading" :data="list" height="100%" style="width: 100%" stripe>
      <el-table-column prop="instanceNo" label="流程单号" width="185">
        <template #default="{ row }">
          <span class="slim-mono">{{ row.instanceNo }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="title" label="流程标题" min-width="200" show-overflow-tooltip />
      <el-table-column prop="flowName" label="流程模型" width="150" />
      <el-table-column prop="starterName" label="发起人" width="110" />
      <el-table-column prop="nodeName" label="当前节点" width="145" />
      <el-table-column label="状态" width="96">
        <template #default="{ row }">
          <el-tag :type="statusMeta(row.bizStatus).type" effect="light">
            {{ statusMeta(row.bizStatus).label }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="time" label="发起时间" width="168">
        <template #default="{ row }">
          <span class="slim-mono">{{ row.time }}</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="230" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openDetail(row)">详情</el-button>
          <el-button
            v-if="row.bizStatus === 'RUNNING' && row.taskId"
            v-perm="'flow:admin:operate'"
            link
            type="warning"
            @click="openReassign(row)"
          >
            调整审批人
          </el-button>
          <el-button
            v-if="row.bizStatus === 'RUNNING'"
            v-perm="'flow:admin:operate'"
            link
            type="danger"
            @click="handleTerminate(row)"
          >
            强制终止
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <FlowInstanceDrawer v-model="drawerVisible" :instance-id="activeInstanceId" @changed="loadTable" />

    <el-dialog v-model="reassignDialog" title="调整当前节点审批人" width="460px">
      <el-form label-position="top">
        <el-form-item label="新审批人" required>
          <SlimDialogPicker
            v-model="reassignUserIds"
            code="picker:user"
            multiple
            placeholder="请选择新的审批人"
          />
        </el-form-item>
        <el-form-item label="调整说明（可选）">
          <el-input
            v-model="reassignReason"
            type="textarea"
            :rows="3"
            placeholder="如：原审批人休假，临时改派"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="reassignDialog = false">取消</el-button>
        <el-button type="primary" :loading="operating" @click="submitReassign">保存</el-button>
      </template>
    </el-dialog>
  </SlimPageShell>
</template>
