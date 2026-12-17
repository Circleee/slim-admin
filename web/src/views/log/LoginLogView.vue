<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { cleanLoginLogsApi, deleteLoginLogApi } from '@/api/system'
import SlimLsTab from '@/components/engines/SlimLsTab/SlimLsTab.vue'

const tabRef = ref<InstanceType<typeof SlimLsTab> | null>(null)
const cleaning = ref(false)

async function handleAction(payload: { code: string; row?: Record<string, unknown> }) {
  const row = payload.row
  if (!row) return
  if (payload.code === 'delete') {
    const id = String(row.id ?? '')
    const username = String(row.username ?? '')
    try {
      await ElMessageBox.confirm(`确认删除登录记录「${username}」吗？`, '删除确认', {
        confirmButtonText: '确认删除',
        cancelButtonText: '取消',
        type: 'warning'
      })
    } catch {
      return
    }
    try {
      await deleteLoginLogApi(id)
      ElMessage.success('删除成功')
      tabRef.value?.reload()
    } catch (err: unknown) {
      ElMessage.error(err instanceof Error ? err.message : '删除失败')
    }
  }
}

async function handleClean() {
  try {
    await ElMessageBox.confirm('确认清空全部登录日志吗？该操作不可恢复。', '清空确认', {
      confirmButtonText: '确认清空',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }
  cleaning.value = true
  try {
    await cleanLoginLogsApi()
    ElMessage.success('登录日志已清空')
    tabRef.value?.reload(true)
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '清空失败')
  } finally {
    cleaning.value = false
  }
}
</script>

<template>
  <SlimLsTab ref="tabRef" code="sys:login-log" @action="handleAction">
    <template #toolbar-extra>
      <el-button v-perm="'sys:loginlog:delete'" type="danger" plain :loading="cleaning" @click="handleClean">
        清空日志
      </el-button>
    </template>

    <template #col:username="{ row }">
      <strong class="slim-mono">{{ row.username || '-' }}</strong>
    </template>

    <template #col:ip_addr="{ row }">
      <span class="slim-mono">{{ row.ip_addr || '-' }}</span>
    </template>
  </SlimLsTab>
</template>
