<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import {
  handleSupAlertApi,
  levelBadgeStyle,
  type SupAlertLevelRecord,
  type SupAlertRecord
} from '@/api/supervise'

const props = defineProps<{
  modelValue: boolean
  alert: SupAlertRecord | null
  levels: SupAlertLevelRecord[]
}>()

const emit = defineEmits<{
  'update:modelValue': [visible: boolean]
  saved: []
}>()

const onlyChangedFields = ref(true)
const savingHandle = ref(false)
const handleForm = reactive({
  status: 'RESOLVED',
  handleNote: ''
})

watch(
  () => props.alert,
  (row) => {
    if (!row) return
    onlyChangedFields.value = true
    handleForm.status = row.status === 'OPEN' || row.status === 'AUTO_RESOLVED' ? 'RESOLVED' : row.status
    handleForm.handleNote = row.handleNote || ''
  },
  { immediate: true }
)

function resolveLevelDisplay(row: SupAlertRecord) {
  if (row.severityName && row.severityColor) {
    return { label: row.severityName, color: row.severityColor }
  }
  const hit = props.levels.find((l) => l.levelCode === row.severity)
  if (hit) return { label: hit.levelName, color: hit.colorHex }
  switch (row.severity) {
    case 'RED':
      return { label: '红色预警', color: '#dc2626' }
    case 'ORANGE':
      return { label: '橙色预警', color: '#ea580c' }
    case 'YELLOW':
      return { label: '黄色预警', color: '#ca8a04' }
    default:
      return { label: '蓝色预警', color: '#2563eb' }
  }
}

function statusMeta(s: string) {
  switch (s) {
    case 'PROCESSING':
      return { label: '处理中', type: 'warning' as const }
    case 'RESOLVED':
      return { label: '已整改', type: 'success' as const }
    case 'AUTO_RESOLVED':
      return { label: '自动解除', type: 'success' as const }
    case 'IGNORED':
      return { label: '已忽略', type: 'info' as const }
    default:
      return { label: '待处理', type: 'danger' as const }
  }
}

function parseJsonSafe<T>(raw: string, fallback: T): T {
  try {
    return JSON.parse(raw) as T
  } catch {
    return fallback
  }
}

const activeTrace = computed<string[]>(() => {
  if (!props.alert) return []
  const arr = parseJsonSafe<unknown[]>(props.alert.hitTraceJson || '[]', [])
  return Array.isArray(arr) ? arr.map(String) : []
})

const activeDiffRows = computed(() => {
  if (!props.alert) return []
  const diffs = parseJsonSafe<{ field: string; before: unknown; after: unknown }[]>(
    props.alert.diffJson || '[]',
    []
  )
  if (onlyChangedFields.value) {
    return diffs.map((d) => ({ ...d, changed: true }))
  }
  const beforeMap = parseJsonSafe<Record<string, unknown>>(props.alert.beforeJson || '{}', {})
  const afterMap = parseJsonSafe<Record<string, unknown>>(props.alert.afterJson || '{}', {})
  const diffSet = new Set(diffs.map((d) => d.field))
  const keys = Array.from(new Set([...Object.keys(beforeMap), ...Object.keys(afterMap)]))
  return keys.map((k) => ({
    field: k,
    before: beforeMap[k],
    after: afterMap[k],
    changed: diffSet.has(k)
  }))
})

const activeSqlRows = computed<Record<string, unknown>[]>(() => {
  if (!props.alert || props.alert.opType !== 'SQL') return []
  const parsed = parseJsonSafe<unknown>(props.alert.afterJson || '[]', [])
  return Array.isArray(parsed) ? (parsed as Record<string, unknown>[]) : []
})

async function submitHandle() {
  if (!props.alert) return
  savingHandle.value = true
  try {
    await handleSupAlertApi(props.alert.id, {
      status: handleForm.status,
      handleNote: handleForm.handleNote
    })
    ElMessage.success('保存成功')
    emit('update:modelValue', false)
    emit('saved')
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '处置保存失败')
  } finally {
    savingHandle.value = false
  }
}
</script>

<template>
  <el-drawer
    :model-value="modelValue"
    :title="alert ? `预警详情 · ${alert.ruleName}` : '预警详情'"
    size="min(780px, 92vw)"
    destroy-on-close
    @update:model-value="(v: boolean) => emit('update:modelValue', v)"
  >
    <div v-if="alert" class="detail-body">
      <div class="detail-header-card">
        <div class="dh-top">
          <span class="lvl-pill" :style="levelBadgeStyle(resolveLevelDisplay(alert).color)">
            <span class="pill-dot" :style="{ background: resolveLevelDisplay(alert).color }" />
            <span>{{ resolveLevelDisplay(alert).label }}</span>
          </span>
          <el-tag :type="statusMeta(alert.status).type" effect="light">
            {{ statusMeta(alert.status).label }}
          </el-tag>
          <el-tag v-if="alert.overdue" type="danger" effect="dark">已超处置时限</el-tag>
          <span class="slim-mono dh-time">{{ alert.createTime }}</span>
        </div>
        <div class="dh-summary">{{ alert.summary }}</div>
        <div class="dh-meta slim-mono">
          <span>对象：{{ alert.tableName }}</span>
          <span>·</span>
          <span>动作：{{ alert.opType }}</span>
          <span>·</span>
          <span>主键：{{ alert.pkValue || '-' }}</span>
          <template v-if="alert.deadlineTime">
            <span>·</span>
            <span>处置截止：{{ alert.deadlineTime }}</span>
          </template>
        </div>
        <div v-if="alert.handlerScopeSummary" class="dh-owner">
          分管责任范围：{{ alert.handlerScopeSummary }}
        </div>
      </div>

      <div v-if="activeTrace.length" class="block-section">
        <div class="block-title">规则命中轨迹</div>
        <div class="trace-box">
          <div v-for="(line, i) in activeTrace" :key="i" class="trace-line slim-mono">{{ line }}</div>
        </div>
      </div>

      <div v-if="alert.opType !== 'SQL'" class="block-section">
        <div class="block-head">
          <span class="block-title">字段级变更前后对比（Diff）</span>
          <el-switch v-model="onlyChangedFields" active-text="仅看差异字段" inactive-text="全部字段" />
        </div>
        <table v-if="activeDiffRows.length" class="diff-table">
          <thead>
            <tr>
              <th style="width: 180px">字段名</th>
              <th>变更前（旧值）</th>
              <th>变更后（新值）</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="d in activeDiffRows" :key="d.field" :class="{ 'is-changed': d.changed }">
              <td class="slim-mono">
                <strong>{{ d.field }}</strong>
              </td>
              <td class="slim-mono" :class="{ 'cell-old': d.changed }">{{ d.before ?? 'null' }}</td>
              <td class="slim-mono" :class="{ 'cell-new': d.changed }">{{ d.after ?? 'null' }}</td>
            </tr>
          </tbody>
        </table>
        <div v-else class="muted-txt">无字段差异快照</div>
      </div>

      <div v-else class="block-section">
        <div class="block-title">巡检异常样本快照（最多展示 20 条）</div>
        <el-table
          v-if="activeSqlRows.length"
          :data="activeSqlRows"
          max-height="260"
          border
          stripe
          style="width: 100%"
        >
          <el-table-column
            v-for="col in Object.keys(activeSqlRows[0] || {})"
            :key="col"
            :prop="col"
            :label="col"
            min-width="120"
            show-overflow-tooltip
          />
        </el-table>
        <div v-else class="muted-txt">暂无样本明细</div>
      </div>

      <div v-perm="'sup:alert:handle'" class="block-section handle-box">
        <div class="block-title">预警处置记录</div>
        <el-alert
          v-if="alert.status === 'AUTO_RESOLVED'"
          type="success"
          :closable="false"
          show-icon
          style="margin-bottom: 10px"
          :title="`该预警已于 ${alert.handleTime || '刚刚'} 由系统自动解除：${alert.handleNote || '异常已恢复正常'}`"
        />
        <el-alert
          v-if="alert.canHandle === false"
          type="warning"
          :closable="false"
          show-icon
          title="当前账号非该报警等级的分管责任人或处理角色，仅可查看，不能提交处置。"
        />
        <el-form v-else label-width="92px">
          <el-form-item label="处置状态">
            <el-radio-group v-model="handleForm.status">
              <el-radio-button value="PROCESSING">处理中</el-radio-button>
              <el-radio-button value="RESOLVED">已整改</el-radio-button>
              <el-radio-button value="IGNORED">已忽略</el-radio-button>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="处置意见">
            <el-input
              v-model="handleForm.handleNote"
              type="textarea"
              :rows="3"
              placeholder="填写核查结论、整改措施或忽略说明"
            />
          </el-form-item>
        </el-form>
      </div>
    </div>

    <template #footer>
      <el-button @click="emit('update:modelValue', false)">取消</el-button>
      <el-button
        v-if="alert?.canHandle !== false"
        v-perm="'sup:alert:handle'"
        type="primary"
        :loading="savingHandle"
        @click="submitHandle"
      >
        保存
      </el-button>
    </template>
  </el-drawer>
</template>

<style lang="scss" scoped>
.detail-body {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.detail-header-card {
  padding: 14px 16px;
  border-radius: var(--slim-radius);
  background: var(--slim-bg-subtle);
  border: 1px solid var(--slim-border);
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.dh-top {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}
.dh-time {
  margin-left: auto;
  font-size: 12.5px;
  color: var(--slim-text-muted);
}
.dh-summary {
  font-size: 14px;
  font-weight: 600;
  color: var(--slim-text-primary);
  line-height: 1.5;
}
.dh-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  font-size: 12.5px;
  color: var(--slim-text-secondary);
}
.dh-owner {
  font-size: 12.5px;
  color: var(--slim-text-muted);
}
.lvl-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 2px 9px;
  border-radius: 6px;
  border: 1px solid transparent;
  font-size: 12.5px;
  font-weight: 600;
  white-space: nowrap;
}
.pill-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
}
.block-section {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.block-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}
.block-title {
  font-size: 13.5px;
  font-weight: 700;
  color: var(--slim-text-primary);
}
.trace-box {
  padding: 10px 12px;
  border-radius: var(--slim-radius);
  background: var(--slim-bg-subtle);
  border: 1px solid var(--slim-border);
}
.trace-line {
  font-size: 12.5px;
  line-height: 1.65;
  color: var(--slim-text-secondary);
}
.diff-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}
.diff-table th,
.diff-table td {
  padding: 7px 10px;
  border: 1px solid var(--slim-border);
  text-align: left;
  word-break: break-all;
}
.diff-table th {
  background: var(--slim-bg-subtle);
  color: var(--slim-text-secondary);
}
.cell-old {
  background: color-mix(in srgb, var(--slim-danger) 10%, transparent);
  color: var(--slim-danger);
}
.cell-new {
  background: color-mix(in srgb, var(--slim-success) 10%, transparent);
  color: var(--slim-success);
}
.handle-box {
  padding-top: 8px;
  border-top: 1px solid var(--slim-border);
}
.muted-txt {
  font-size: 13px;
  color: var(--slim-text-muted);
}
</style>
