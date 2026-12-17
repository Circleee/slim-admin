<script setup lang="ts">
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  fetchOnlineUserPage,
  forceLogoutSessionApi,
  kickOnlineUserApi,
  type OnlineUserRecord
} from '@/api/system'
import SlimPageShell from '@/components/common/SlimPageShell.vue'
import { useTablePage } from '@/composables/useTablePage'

const { list, total, loading, query, pageNum, pageSize, loadTable, handleSearch, resetQuery } = useTablePage({
  defaultQuery: () => ({ username: '', realName: '', ipAddr: '' }),
  fetcher: (q) =>
    fetchOnlineUserPage({
      username: q.username,
      realName: q.realName,
      ipAddr: q.ipAddr,
      pageNum: q.pageNum,
      pageSize: q.pageSize
    }),
  errorText: '加载在线用户列表失败'
})

function formatTtl(seconds: number): string {
  if (seconds < 0) return '长期有效'
  if (seconds === 0) return '即将过期'
  const days = Math.floor(seconds / 86400)
  const hours = Math.floor((seconds % 86400) / 3600)
  const mins = Math.floor((seconds % 3600) / 60)
  if (days > 0) return `${days} 天 ${hours} 小时`
  if (hours > 0) return `${hours} 小时 ${mins} 分`
  if (mins > 0) return `${mins} 分 ${seconds % 60} 秒`
  return `${seconds} 秒`
}

async function handleForceLogout(row: OnlineUserRecord) {
  if (row.current) return
  try {
    await ElMessageBox.confirm(
      `确认强制下线用户「${row.realName || row.username}」（${row.maskedToken}）的当前会话吗？`,
      '强制下线确认',
      {
        confirmButtonText: '确认下线',
        cancelButtonText: '取消',
        type: 'warning'
      }
    )
  } catch {
    return
  }
  try {
    await forceLogoutSessionApi(row.sessionId)
    ElMessage.success('已强制下线该会话')
    await loadTable()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '操作失败')
  }
}

async function handleKickAll(row: OnlineUserRecord) {
  if (row.current) return
  try {
    await ElMessageBox.confirm(
      `确认强制下线用户「${row.realName || row.username}」在全部终端的登录会话吗？`,
      '踢出全部会话确认',
      {
        confirmButtonText: '确认下线',
        cancelButtonText: '取消',
        type: 'warning'
      }
    )
  } catch {
    return
  }
  try {
    await kickOnlineUserApi(row.userId)
    ElMessage.success('已强制下线该用户全部会话')
    await loadTable()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '操作失败')
  }
}
</script>

<template>
  <SlimPageShell
    v-model:page-num="pageNum"
    v-model:page-size="pageSize"
    title="在线用户"
    :total="total"
    show-pager
    @page-change="loadTable"
  >
    <template #filter>
      <el-input
        v-model="query.username"
        placeholder="登录账号..."
        clearable
        style="width: 170px"
        @keyup.enter="handleSearch"
      />
      <el-input
        v-model="query.realName"
        placeholder="用户姓名..."
        clearable
        style="width: 170px"
        @keyup.enter="handleSearch"
      />
      <el-input
        v-model="query.ipAddr"
        placeholder="登录地址..."
        clearable
        style="width: 170px"
        @keyup.enter="handleSearch"
      />
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button @click="resetQuery">重置</el-button>
    </template>

    <template #toolbar>
      <el-button type="primary" plain @click="loadTable">刷新列表</el-button>
    </template>

    <el-table v-loading="loading" :data="list" height="100%" style="width: 100%" stripe>
      <el-table-column prop="username" label="登录账号" min-width="175">
        <template #default="{ row }">
          <div class="account-cell">
            <strong class="slim-mono">{{ row.username }}</strong>
            <el-tag v-if="row.current" type="success" effect="light">当前会话</el-tag>
          </div>
        </template>
      </el-table-column>
      <el-table-column prop="realName" label="姓名" width="115">
        <template #default="{ row }">{{ row.realName || '-' }}</template>
      </el-table-column>
      <el-table-column prop="orgName" label="所属机构" min-width="150" show-overflow-tooltip>
        <template #default="{ row }">{{ row.orgName || '-' }}</template>
      </el-table-column>
      <el-table-column prop="ipAddr" label="登录地址" width="140">
        <template #default="{ row }">
          <span class="slim-mono">{{ row.ipAddr || '-' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="客户端环境" min-width="155" show-overflow-tooltip>
        <template #default="{ row }">{{ row.browser || '-' }} / {{ row.os || '-' }}</template>
      </el-table-column>
      <el-table-column prop="maskedToken" label="会话标识" width="155">
        <template #default="{ row }">
          <span class="slim-mono">{{ row.maskedToken }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="loginTime" label="登录时间" width="170">
        <template #default="{ row }">
          <span class="slim-mono">{{ row.loginTime || '-' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="剩余有效期" width="130">
        <template #default="{ row }">
          <el-tag type="info" effect="light">{{ formatTtl(row.timeoutSeconds) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="170" fixed="right">
        <template #default="{ row }">
          <el-button
            v-perm="'sys:online:forceLogout'"
            link
            type="danger"
            :disabled="row.current"
            @click="handleForceLogout(row)"
          >
            强制下线
          </el-button>
          <el-button
            v-perm="'sys:online:forceLogout'"
            link
            type="warning"
            :disabled="row.current"
            @click="handleKickAll(row)"
          >
            踢出全部
          </el-button>
        </template>
      </el-table-column>
    </el-table>
  </SlimPageShell>
</template>

<style lang="scss" scoped>
.account-cell {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}
</style>
