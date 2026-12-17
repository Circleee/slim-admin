<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { cleanNotifyLogsApi, deleteNotifyLogApi } from '@/api/system'
import SlimLsTab from '@/components/engines/SlimLsTab/SlimLsTab.vue'

const tabRef = ref<InstanceType<typeof SlimLsTab> | null>(null)
const detailVisible = ref(false)
const detailItem = ref<Record<string, unknown> | null>(null)
const cleaning = ref(false)

function openDetail(row: Record<string, unknown>) {
  detailItem.value = row
  detailVisible.value = true
}

async function handleAction(payload: { code: string; row?: Record<string, unknown> }) {
  const row = payload.row
  if (!row) return
  if (payload.code === 'view' || payload.code === 'link:title') {
    openDetail(row)
    return
  }
  if (payload.code === 'delete') {
    const id = String(row.id ?? '')
    const title = String(row.title ?? '')
    try {
      await ElMessageBox.confirm(`确认删除发送日志「${title}」吗？`, '删除确认', {
        confirmButtonText: '确认删除',
        cancelButtonText: '取消',
        type: 'warning'
      })
    } catch {
      return
    }
    try {
      await deleteNotifyLogApi(id)
      ElMessage.success('删除成功')
      tabRef.value?.reload()
    } catch (err: unknown) {
      ElMessage.error(err instanceof Error ? err.message : '删除失败')
    }
  }
}

async function handleClean() {
  try {
    await ElMessageBox.confirm('确认清空全部发送日志吗？清空后无法恢复。', '清空日志', {
      confirmButtonText: '确认清空',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }
  cleaning.value = true
  try {
    await cleanNotifyLogsApi()
    ElMessage.success('已清空发送日志')
    tabRef.value?.reload(true)
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '清空失败')
  } finally {
    cleaning.value = false
  }
}

function categoryLabel(cat: unknown) {
  if (cat === 'FLOW') return '审批待办'
  if (cat === 'SUPERVISE') return '数据预警'
  if (cat === 'NOTICE') return '通知公告'
  return '系统消息'
}

function channelTypeLabel(type: unknown) {
  if (type === 'WEBHOOK') return '通用回调'
  return '站内信'
}
</script>

<template>
  <div class="notify-log-page">
    <SlimLsTab ref="tabRef" code="sys:notify-log" @action="handleAction">
      <template #toolbar-extra>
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

      <template #col:recipient_summary="{ row }">
        <span>{{ row.recipient_summary || `共 ${row.recipient_count ?? 0} 人` }}</span>
      </template>

      <template #col:cost_ms="{ row }">
        <span class="slim-mono">{{ row.cost_ms ?? 0 }} ms</span>
      </template>
    </SlimLsTab>

    <el-drawer v-model="detailVisible" title="发送日志详情" size="500px">
      <el-descriptions v-if="detailItem" :column="1" border>
        <el-descriptions-item label="消息标题">{{ detailItem.title }}</el-descriptions-item>
        <el-descriptions-item label="通知通道">
          {{ detailItem.channel_name }}（{{ channelTypeLabel(detailItem.channel_type) }}）
        </el-descriptions-item>
        <el-descriptions-item label="通道编码">
          <span class="slim-mono">{{ detailItem.channel_code }}</span>
        </el-descriptions-item>
        <el-descriptions-item label="业务分类">
          {{ categoryLabel(detailItem.category) }}
        </el-descriptions-item>
        <el-descriptions-item label="接收人数">{{ detailItem.recipient_count ?? 0 }} 人</el-descriptions-item>
        <el-descriptions-item label="接收人摘要">
          {{ detailItem.recipient_summary || '-' }}
        </el-descriptions-item>
        <el-descriptions-item label="发送结果">
          <el-tag :type="detailItem.status === 'SUCCESS' ? 'success' : 'danger'" effect="light">
            {{ detailItem.status === 'SUCCESS' ? '成功' : '失败' }}
          </el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="耗时">{{ detailItem.cost_ms ?? 0 }} ms</el-descriptions-item>
        <el-descriptions-item label="发送时间">
          <span class="slim-mono">{{ detailItem.create_time || '-' }}</span>
        </el-descriptions-item>
        <el-descriptions-item v-if="detailItem.error_msg" label="失败原因">
          <span class="err-text">{{ detailItem.error_msg }}</span>
        </el-descriptions-item>
      </el-descriptions>
      <template #footer>
        <el-button @click="detailVisible = false">取消</el-button>
      </template>
    </el-drawer>
  </div>
</template>

<style lang="scss" scoped>
.notify-log-page {
  width: 100%;
  height: 100%;
  min-height: 0;
}
.err-text {
  color: #dc2626;
  white-space: pre-wrap;
  word-break: break-word;
}
</style>
