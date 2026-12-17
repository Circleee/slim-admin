<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { cleanOperLogsApi, deleteOperLogApi } from '@/api/system'
import SlimLsTab from '@/components/engines/SlimLsTab/SlimLsTab.vue'

const tabRef = ref<InstanceType<typeof SlimLsTab> | null>(null)
const detailVisible = ref(false)
const activeRow = ref<Record<string, unknown> | null>(null)
const cleaning = ref(false)

function openDetail(row: Record<string, unknown>) {
  activeRow.value = row
  detailVisible.value = true
}

async function handleAction(payload: { code: string; row?: Record<string, unknown> }) {
  const row = payload.row
  if (!row) return
  if (payload.code === 'view') {
    openDetail(row)
    return
  }
  if (payload.code === 'delete') {
    const id = String(row.id ?? '')
    const label = `${String(row.module ?? '')} · ${String(row.action ?? '')}`
    try {
      await ElMessageBox.confirm(`确认删除操作日志「${label}」吗？`, '删除确认', {
        confirmButtonText: '确认删除',
        cancelButtonText: '取消',
        type: 'warning'
      })
    } catch {
      return
    }
    try {
      await deleteOperLogApi(id)
      ElMessage.success('删除成功')
      tabRef.value?.reload()
    } catch (err: unknown) {
      ElMessage.error(err instanceof Error ? err.message : '删除失败')
    }
  }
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
  cleaning.value = true
  try {
    await cleanOperLogsApi()
    ElMessage.success('操作日志已清空')
    tabRef.value?.reload(true)
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '清空失败')
  } finally {
    cleaning.value = false
  }
}
</script>

<template>
  <div class="oper-log-page">
    <SlimLsTab ref="tabRef" code="sys:oper-log" @action="handleAction">
      <template #toolbar-extra>
        <el-button v-perm="'sys:operlog:delete'" type="danger" plain :loading="cleaning" @click="handleClean">
          清空日志
        </el-button>
      </template>

      <template #col:request_url="{ row }">
        <el-tag v-if="row.http_method" type="info" effect="light" style="margin-right: 6px">
          {{ row.http_method }}
        </el-tag>
        <span class="slim-mono">{{ row.request_url || '-' }}</span>
      </template>

      <template #col:oper_real_name="{ row }">
        <span>{{ row.oper_real_name || row.oper_username || '-' }}</span>
      </template>

      <template #col:oper_ip="{ row }">
        <span class="slim-mono">{{ row.oper_ip || '-' }}</span>
      </template>

      <template #col:cost_ms="{ row }">
        <span class="slim-mono">{{ row.cost_ms ?? 0 }} ms</span>
      </template>
    </SlimLsTab>

    <el-drawer v-model="detailVisible" title="操作日志详情" size="520px">
      <el-descriptions v-if="activeRow" :column="1" border>
        <el-descriptions-item label="业务模块">
          {{ activeRow.module }} · {{ activeRow.action }}
        </el-descriptions-item>
        <el-descriptions-item label="请求方式">
          {{ activeRow.http_method }} {{ activeRow.request_url }}
        </el-descriptions-item>
        <el-descriptions-item label="处理方法">{{ activeRow.method || '-' }}</el-descriptions-item>
        <el-descriptions-item label="操作人员">
          {{ activeRow.oper_real_name || '-' }} ({{ activeRow.oper_username || '-' }}) /
          {{ activeRow.oper_org_name || '-' }}
        </el-descriptions-item>
        <el-descriptions-item label="客户端地址">{{ activeRow.oper_ip || '-' }}</el-descriptions-item>
        <el-descriptions-item label="执行耗时">{{ activeRow.cost_ms ?? 0 }} ms</el-descriptions-item>
        <el-descriptions-item label="请求参数">
          <pre class="log-pre">{{ activeRow.request_params || '-' }}</pre>
        </el-descriptions-item>
        <el-descriptions-item label="响应摘要">
          <pre class="log-pre">{{ activeRow.response_summary || '-' }}</pre>
        </el-descriptions-item>
        <el-descriptions-item v-if="activeRow.error_msg" label="异常信息">
          <pre class="log-pre err">{{ activeRow.error_msg }}</pre>
        </el-descriptions-item>
      </el-descriptions>
    </el-drawer>
  </div>
</template>

<style lang="scss" scoped>
.oper-log-page {
  width: 100%;
  height: 100%;
  min-height: 0;
}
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
