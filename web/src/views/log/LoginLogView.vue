<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  cleanLoginLogsApi,
  deleteLoginLogApi,
  exportLoginLogsExcel,
  fetchLoginLogPage,
  type LoginLogRecord
} from '@/api/system'
import FaPageShell from '@/components/common/FaPageShell.vue'
import type { TableColumnOption } from '@/components/common/FaTableToolbar.vue'
import { useTablePage } from '@/composables/useTablePage'

const LOGIN_LOG_COLUMNS: TableColumnOption[] = [
  { key: 'username', label: '登录账号', locked: true },
  { key: 'realName', label: '姓名' },
  { key: 'ipAddr', label: '登录地址' },
  { key: 'browser', label: '浏览器' },
  { key: 'os', label: '操作系统' },
  { key: 'status', label: '结果' },
  { key: 'message', label: '提示信息' },
  { key: 'loginTime', label: '登录时间' }
]

const exporting = ref(false)

const { list, total, loading, query, pageNum, pageSize, loadTable, handleSearch, resetQuery, confirmDelete } =
  useTablePage({
    defaultQuery: () => ({ username: '', status: '' as '' | '1' | '0' }),
    fetcher: (q) =>
      fetchLoginLogPage({
        username: q.username,
        status: q.status === '' ? undefined : Number(q.status),
        pageNum: q.pageNum,
        pageSize: q.pageSize
      }),
    errorText: '加载登录日志失败'
  })

function handleDelete(row: LoginLogRecord) {
  confirmDelete(`登录记录 ${row.username}`, () => deleteLoginLogApi(row.id))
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
  try {
    await cleanLoginLogsApi()
    ElMessage.success('登录日志已清空')
    await loadTable()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '清空失败')
  }
}

async function handleExport() {
  exporting.value = true
  try {
    await exportLoginLogsExcel({
      username: query.username || undefined,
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
    title="登录日志"
    :total="total"
    show-pager
    storage-key="log-login"
    :columns="LOGIN_LOG_COLUMNS"
    :refreshing="loading"
    @page-change="loadTable"
    @refresh="loadTable"
  >
    <template #filter>
      <el-input
        v-model="query.username"
        placeholder="登录账号..."
        clearable
        style="width: 190px"
        @keyup.enter="handleSearch"
      />
      <el-select v-model="query.status" placeholder="登录结果" clearable style="width: 130px">
        <el-option label="成功" value="1" />
        <el-option label="失败" value="0" />
      </el-select>
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button @click="resetQuery">重置</el-button>
    </template>

    <template #toolbar>
      <el-button v-perm="'sys:loginlog:list'" :loading="exporting" @click="handleExport">导出</el-button>
      <el-button v-perm="'sys:loginlog:delete'" type="danger" plain @click="handleClean">清空日志</el-button>
    </template>

    <template #default="{ tableSize, isColVisible }">
      <el-table v-loading="loading" :data="list" :size="tableSize" height="100%" style="width: 100%" stripe>
        <el-table-column v-if="isColVisible('username')" prop="username" label="登录账号" width="140">
          <template #default="{ row }">
            <strong class="fa-mono">{{ row.username }}</strong>
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('realName')" prop="realName" label="姓名" width="120">
          <template #default="{ row }">{{ row.realName || '-' }}</template>
        </el-table-column>
        <el-table-column v-if="isColVisible('ipAddr')" prop="ipAddr" label="登录地址" width="145">
          <template #default="{ row }">
            <span class="fa-mono">{{ row.ipAddr || '-' }}</span>
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('browser')" prop="browser" label="浏览器" width="110" />
        <el-table-column v-if="isColVisible('os')" prop="os" label="操作系统" width="110" />
        <el-table-column v-if="isColVisible('status')" label="结果" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'danger'" effect="light">
              {{ row.status === 1 ? '成功' : '失败' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column
          v-if="isColVisible('message')"
          prop="message"
          label="提示信息"
          min-width="200"
          show-overflow-tooltip
        />
        <el-table-column v-if="isColVisible('loginTime')" prop="loginTime" label="登录时间" width="170">
          <template #default="{ row }">
            <span class="fa-mono">{{ row.loginTime }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="90" fixed="right">
          <template #default="{ row }">
            <el-button v-perm="'sys:loginlog:delete'" link type="danger" @click="handleDelete(row)">
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </template>
  </FaPageShell>
</template>
