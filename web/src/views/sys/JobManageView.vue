<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  cleanJobLogsApi,
  deleteJobApi,
  fetchJobHandlers,
  fetchJobLogPage,
  fetchJobPage,
  runJobOnceApi,
  saveJobApi,
  toggleJobStatusApi,
  updateJobApi,
  type JobHandlerMeta,
  type JobLogRecord,
  type JobRecord
} from '@/api/system'
import SlimPageShell from '@/components/common/SlimPageShell.vue'
import SlimPagination from '@/components/common/SlimPagination.vue'
import type { TableColumnOption } from '@/components/common/SlimTableToolbar.vue'
import { useFormDrawer } from '@/composables/useFormDrawer'
import { useTablePage } from '@/composables/useTablePage'
import { useUserStore } from '@/stores/user'

const JOB_COLUMNS: TableColumnOption[] = [
  { key: 'jobName', label: '任务名称', locked: true },
  { key: 'jobGroup', label: '分组' },
  { key: 'handlerName', label: '处理器' },
  { key: 'cronExpression', label: 'Cron 表达式' },
  { key: 'enabled', label: '状态' },
  { key: 'lastRunTime', label: '上次执行' },
  { key: 'nextRunTime', label: '下次执行' }
]

const userStore = useUserStore()

const CRON_PRESETS = [
  { label: '每 5 分钟', value: '0 */5 * * * ?' },
  { label: '每小时整点', value: '0 0 * * * ?' },
  { label: '每日凌晨 2:00', value: '0 0 2 * * ?' },
  { label: '每周一凌晨 3:00', value: '0 0 3 ? * MON' },
  { label: '每月 1 日凌晨 4:00', value: '0 0 4 1 * ?' }
]

const GROUP_OPTIONS = [
  { label: '系统运维', value: 'SYSTEM' },
  { label: '业务同步', value: 'BUSINESS' },
  { label: '默认分组', value: 'DEFAULT' }
]

const { list, total, loading, query, pageNum, pageSize, loadTable, handleSearch, resetQuery, confirmDelete } =
  useTablePage<JobRecord, { jobName: string; jobGroup: string; enabled: boolean | undefined }>({
    defaultQuery: () => ({ jobName: '', jobGroup: '', enabled: undefined }),
    fetcher: (q) => fetchJobPage(q),
    errorText: '加载定时任务列表失败'
  })

const handlers = ref<JobHandlerMeta[]>([])
const runningId = ref('')
const togglingId = ref('')

// 新增/编辑弹窗
const {
  visible: dialogVisible,
  isEdit,
  saving,
  form,
  openCreate,
  openEdit,
  submit: submitForm
} = useFormDrawer({
  defaultForm: () => ({
    id: '',
    jobName: '',
    jobGroup: 'SYSTEM',
    handlerCode: '',
    cronExpression: '0 0 2 * * ?',
    jobParam: '',
    concurrent: false,
    enabled: false,
    remark: ''
  }),
  mapEdit: (row: JobRecord) => ({
    id: row.id,
    jobName: row.jobName,
    jobGroup: row.jobGroup || 'SYSTEM',
    handlerCode: row.handlerCode,
    cronExpression: row.cronExpression,
    jobParam: row.jobParam || '',
    concurrent: row.concurrent,
    enabled: row.enabled,
    remark: row.remark || ''
  }),
  validate: (f) =>
    !f.jobName.trim() || !f.handlerCode || !f.cronExpression.trim()
      ? '请填写任务名称、处理器和 Cron 表达式'
      : true,
  onSubmit: async (f, edit) => {
    const payload = {
      id: f.id || undefined,
      jobName: f.jobName.trim(),
      jobGroup: f.jobGroup,
      handlerCode: f.handlerCode,
      cronExpression: f.cronExpression.trim(),
      jobParam: f.jobParam.trim(),
      concurrent: f.concurrent,
      enabled: f.enabled,
      remark: f.remark.trim()
    }
    if (edit) {
      await updateJobApi(payload)
      return '保存成功'
    }
    await saveJobApi(payload)
    return '新增成功'
  },
  onSuccess: loadTable
})

const selectedHandler = computed(() => handlers.value.find((h) => h.code === form.handlerCode) || null)

// 执行日志抽屉
const logDrawerVisible = ref(false)
const logJob = ref<JobRecord | null>(null)
const logLoading = ref(false)
const logList = ref<JobLogRecord[]>([])
const logTotal = ref(0)
const logPageNum = ref(1)
const logPageSize = ref(20)
const logStatusFilter = ref<number | undefined>(undefined)

function groupLabel(val: string) {
  return GROUP_OPTIONS.find((g) => g.value === val)?.label || val || '默认分组'
}

async function loadHandlers() {
  try {
    handlers.value = await fetchJobHandlers()
  } catch {
    handlers.value = []
  }
}

function handleHandlerChange(code: string) {
  const found = handlers.value.find((h) => h.code === code)
  if (found && !form.jobParam.trim()) {
    form.jobParam = found.defaultParam
  }
}

function openAdd() {
  const first = handlers.value[0]
  openCreate({
    handlerCode: first?.code || '',
    jobParam: first?.defaultParam || ''
  })
}

async function handleToggleStatus(row: JobRecord, nextVal: boolean) {
  togglingId.value = row.id
  try {
    const updated = await toggleJobStatusApi(row.id, nextVal)
    row.enabled = updated.enabled
    row.nextRunTime = updated.nextRunTime
    ElMessage.success(updated.enabled ? '任务已启用' : '任务已暂停')
  } catch (err: unknown) {
    row.enabled = !nextVal
    ElMessage.error(err instanceof Error ? err.message : '状态切换失败')
  } finally {
    togglingId.value = ''
  }
}

async function handleRunOnce(row: JobRecord) {
  try {
    await ElMessageBox.confirm(`确认立即执行一次「${row.jobName}」吗？`, '手动执行', {
      confirmButtonText: '确认',
      cancelButtonText: '取消',
      type: 'info'
    })
  } catch {
    return
  }
  runningId.value = row.id
  try {
    const res = await runJobOnceApi(row.id)
    if (res.status === 1) {
      ElMessage.success(res.message || '执行成功')
    } else {
      ElMessage.warning(res.message || '执行失败，请查看执行日志')
    }
    await loadTable()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '执行失败')
  } finally {
    runningId.value = ''
  }
}

async function openLogs(row: JobRecord | null = null) {
  logJob.value = row
  logPageNum.value = 1
  logStatusFilter.value = undefined
  logDrawerVisible.value = true
  await loadJobLogs()
}

async function loadJobLogs() {
  logLoading.value = true
  try {
    const res = await fetchJobLogPage({
      jobId: logJob.value?.id,
      status: logStatusFilter.value,
      pageNum: logPageNum.value,
      pageSize: logPageSize.value
    })
    logList.value = res.records || []
    logTotal.value = res.total || 0
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '加载执行日志失败')
  } finally {
    logLoading.value = false
  }
}

async function handleCleanLogs() {
  const title = logJob.value ? `清空「${logJob.value.jobName}」的全部执行日志` : '清空全部定时任务执行日志'
  try {
    await ElMessageBox.confirm(`确认${title}吗？清空后不可恢复。`, '清空日志', {
      confirmButtonText: '确认',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }
  try {
    await cleanJobLogsApi(logJob.value?.id)
    ElMessage.success('执行日志已清空')
    logPageNum.value = 1
    await loadJobLogs()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '清空失败')
  }
}

onMounted(() => {
  loadHandlers()
})
</script>

<template>
  <SlimPageShell
    v-model:page-num="pageNum"
    v-model:page-size="pageSize"
    title="定时任务"
    :total="total"
    show-pager
    storage-key="sys-job"
    :columns="JOB_COLUMNS"
    :refreshing="loading"
    @page-change="loadTable"
    @refresh="loadTable"
  >
    <template #filter>
      <el-input
        v-model="query.jobName"
        placeholder="任务名称..."
        clearable
        style="width: 200px"
        @keyup.enter="handleSearch"
      />
      <el-select v-model="query.jobGroup" placeholder="任务分组" clearable style="width: 140px">
        <el-option v-for="g in GROUP_OPTIONS" :key="g.value" :label="g.label" :value="g.value" />
      </el-select>
      <el-select v-model="query.enabled" placeholder="运行状态" clearable style="width: 130px">
        <el-option label="运行中" :value="true" />
        <el-option label="已暂停" :value="false" />
      </el-select>
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button @click="resetQuery">重置</el-button>
    </template>

    <template #toolbar>
      <el-button @click="openLogs(null)">全部执行日志</el-button>
      <el-button v-perm="'sys:job:add'" type="primary" @click="openAdd">+ 新增任务</el-button>
    </template>

    <template #default="{ tableSize, isColVisible }">
      <el-table v-loading="loading" :data="list" :size="tableSize" height="100%" style="width: 100%" stripe>
        <el-table-column
          v-if="isColVisible('jobName')"
          prop="jobName"
          label="任务名称"
          min-width="170"
          show-overflow-tooltip
        />
        <el-table-column v-if="isColVisible('jobGroup')" label="分组" width="110">
          <template #default="{ row }">
            <el-tag type="info" effect="light">{{ groupLabel(row.jobGroup) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column
          v-if="isColVisible('handlerName')"
          prop="handlerName"
          label="处理器"
          min-width="150"
          show-overflow-tooltip
        />
        <el-table-column
          v-if="isColVisible('cronExpression')"
          prop="cronExpression"
          label="Cron 表达式"
          width="155"
        >
          <template #default="{ row }">
            <span class="slim-mono">{{ row.cronExpression }}</span>
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('enabled')" label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-switch
              v-model="row.enabled"
              :loading="togglingId === row.id"
              :disabled="!userStore.hasPerm('sys:job:edit')"
              @change="(val: string | number | boolean) => handleToggleStatus(row, Boolean(val))"
            />
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('lastRunTime')" label="上次执行" width="180">
          <template #default="{ row }">
            <div v-if="row.lastRunTime" class="last-run-cell">
              <el-tag :type="row.lastRunStatus === 1 ? 'success' : 'danger'" effect="light">
                {{ row.lastRunStatus === 1 ? '成功' : '失败' }}
              </el-tag>
              <span class="slim-mono time-sub">{{ row.lastRunTime }}</span>
            </div>
            <span v-else class="muted-text">尚未执行</span>
          </template>
        </el-table-column>
        <el-table-column v-if="isColVisible('nextRunTime')" label="下次执行" width="170">
          <template #default="{ row }">
            <span v-if="row.nextRunTime" class="slim-mono">{{ row.nextRunTime }}</span>
            <span v-else class="muted-text">已暂停</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="240" fixed="right">
          <template #default="{ row }">
            <el-button
              v-perm="'sys:job:run'"
              link
              type="primary"
              :loading="runningId === row.id"
              @click="handleRunOnce(row)"
            >
              执行一次
            </el-button>
            <el-button link type="primary" @click="openLogs(row)">日志</el-button>
            <el-button v-perm="'sys:job:edit'" link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button
              v-perm="'sys:job:delete'"
              link
              type="danger"
              @click="confirmDelete(row.jobName, () => deleteJobApi(row.id))"
            >
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </template>

    <template #extra>
      <!-- 新增 / 编辑定时任务弹窗 -->
      <el-dialog
        v-model="dialogVisible"
        :title="isEdit ? '编辑定时任务' : '新增定时任务'"
        width="580px"
        destroy-on-close
      >
        <el-form label-width="120px">
          <el-form-item label="任务名称" required>
            <el-input v-model="form.jobName" placeholder="如：定时清理过期操作日志" />
          </el-form-item>
          <el-form-item label="任务分组">
            <el-select v-model="form.jobGroup" style="width: 100%">
              <el-option v-for="g in GROUP_OPTIONS" :key="g.value" :label="g.label" :value="g.value" />
            </el-select>
          </el-form-item>
          <el-form-item label="任务处理器" required>
            <el-select
              v-model="form.handlerCode"
              placeholder="请选择已注册处理器"
              style="width: 100%"
              @change="handleHandlerChange"
            >
              <el-option
                v-for="h in handlers"
                :key="h.code"
                :label="`${h.name}（${h.code}）`"
                :value="h.code"
              />
            </el-select>
            <div v-if="selectedHandler" class="field-hint">{{ selectedHandler.description }}</div>
          </el-form-item>
          <el-form-item label="Cron 表达式" required>
            <el-input
              v-model="form.cronExpression"
              placeholder="标准 6 位：秒 分 时 日 月 周，如 0 0 2 * * ?"
            />
            <div class="cron-presets">
              <button
                v-for="p in CRON_PRESETS"
                :key="p.value"
                type="button"
                class="preset-chip"
                :class="{ active: form.cronExpression.trim() === p.value }"
                @click="form.cronExpression = p.value"
              >
                {{ p.label }}
              </button>
            </div>
          </el-form-item>
          <el-form-item label="任务参数">
            <el-input
              v-model="form.jobParam"
              type="textarea"
              :rows="2"
              placeholder='可选 JSON 参数，例如 {"retainDays": 90}'
            />
          </el-form-item>
          <el-form-item label="允许并发">
            <el-switch v-model="form.concurrent" active-text="允许" inactive-text="禁止重叠" />
          </el-form-item>
          <el-form-item label="启用状态">
            <el-switch v-model="form.enabled" active-text="立即启动" inactive-text="暂不启用" />
          </el-form-item>
          <el-form-item label="备注">
            <el-input v-model="form.remark" type="textarea" :rows="2" placeholder="选填说明" />
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="dialogVisible = false">取消</el-button>
          <el-button type="primary" :loading="saving" @click="submitForm">保存</el-button>
        </template>
      </el-dialog>

      <!-- 执行日志抽屉 -->
      <el-drawer
        v-model="logDrawerVisible"
        :title="logJob ? `执行日志 · ${logJob.jobName}` : '全部任务执行日志'"
        size="min(860px, 90vw)"
        destroy-on-close
      >
        <div class="log-drawer-body">
          <div class="log-toolbar">
            <div class="log-filters">
              <el-select
                v-model="logStatusFilter"
                placeholder="执行状态"
                clearable
                style="width: 130px"
                @change="
                  () => {
                    logPageNum = 1
                    loadJobLogs()
                  }
                "
              >
                <el-option label="成功" :value="1" />
                <el-option label="失败" :value="0" />
              </el-select>
              <el-button @click="loadJobLogs">刷新</el-button>
            </div>
            <el-button v-perm="'sys:job:delete'" type="danger" plain @click="handleCleanLogs">
              清空日志
            </el-button>
          </div>

          <div class="log-table-wrap">
            <el-table v-loading="logLoading" :data="logList" height="100%" style="width: 100%" stripe>
              <el-table-column type="expand">
                <template #default="{ row }">
                  <div class="log-expand">
                    <div>
                      <strong>任务参数：</strong>
                      <span class="slim-mono">{{ row.jobParam || '无' }}</span>
                    </div>
                    <div>
                      <strong>执行结果：</strong>
                      <span>{{ row.message || '-' }}</span>
                    </div>
                    <div v-if="row.errorDetail" class="err-box">
                      <strong>异常堆栈：</strong>
                      <pre class="err-pre">{{ row.errorDetail }}</pre>
                    </div>
                  </div>
                </template>
              </el-table-column>
              <el-table-column
                v-if="!logJob"
                prop="jobName"
                label="任务名称"
                min-width="150"
                show-overflow-tooltip
              />
              <el-table-column label="触发方式" width="96" align="center">
                <template #default="{ row }">
                  <el-tag :type="row.triggerType === 'MANUAL' ? 'warning' : 'info'" effect="light">
                    {{ row.triggerType === 'MANUAL' ? '手动' : '定时' }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column label="状态" width="84" align="center">
                <template #default="{ row }">
                  <el-tag :type="row.status === 1 ? 'success' : 'danger'" effect="light">
                    {{ row.status === 1 ? '成功' : '失败' }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column prop="message" label="执行摘要" min-width="220" show-overflow-tooltip />
              <el-table-column label="耗时" width="90" align="right">
                <template #default="{ row }">
                  <span class="slim-mono">{{ row.costMs }}ms</span>
                </template>
              </el-table-column>
              <el-table-column prop="startTime" label="执行时间" width="170">
                <template #default="{ row }">
                  <span class="slim-mono">{{ row.startTime }}</span>
                </template>
              </el-table-column>
            </el-table>
          </div>

          <div class="log-pager">
            <SlimPagination
              v-model:page-num="logPageNum"
              v-model:page-size="logPageSize"
              :total="logTotal"
              @change="loadJobLogs"
            />
          </div>
        </div>
      </el-drawer>
    </template>
  </SlimPageShell>
</template>

<style lang="scss" scoped>
.last-run-cell {
  display: flex;
  align-items: center;
  gap: 8px;
}
.time-sub {
  font-size: 12.5px;
  color: var(--slim-text-secondary);
}
.muted-text {
  color: var(--slim-text-muted);
  font-size: 13px;
}
.field-hint {
  margin-top: 6px;
  font-size: 12.5px;
  line-height: 1.5;
  color: var(--slim-text-muted);
}
.cron-presets {
  margin-top: 8px;
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}
.preset-chip {
  padding: 3px 10px;
  border-radius: 99px;
  border: 1px solid var(--slim-border);
  background: var(--slim-bg-subtle);
  color: var(--slim-text-secondary);
  font-size: 12px;
  cursor: pointer;
  transition: all 0.14s ease;
}
.preset-chip:hover,
.preset-chip.active {
  border-color: var(--slim-primary);
  background: var(--slim-primary-soft);
  color: var(--slim-primary);
}

.log-drawer-body {
  height: 100%;
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.log-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}
.log-filters {
  display: flex;
  align-items: center;
  gap: 10px;
}
.log-table-wrap {
  flex: 1;
  min-height: 0;
}
.log-pager {
  display: flex;
  justify-content: flex-end;
  padding-top: 4px;
}
.log-expand {
  padding: 10px 18px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  font-size: 13px;
  color: var(--slim-text-secondary);
}
.err-box {
  margin-top: 4px;
}
.err-pre {
  margin: 6px 0 0;
  padding: 10px 12px;
  border-radius: var(--slim-radius);
  background: var(--slim-bg-subtle);
  border: 1px solid var(--slim-border);
  color: var(--slim-danger);
  font-size: 12px;
  line-height: 1.5;
  white-space: pre-wrap;
  word-break: break-all;
  max-height: 220px;
  overflow-y: auto;
}
</style>
