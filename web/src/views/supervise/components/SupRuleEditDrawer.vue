<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import type { DatasourceOption } from '@/api/cmpt'
import {
  formatSlaDuration,
  saveSupRuleApi,
  updateSupRuleApi,
  type CdcSourceRecord,
  type SupAlertLevelRecord,
  type SupRuleRecord
} from '@/api/supervise'

const props = defineProps<{
  sourceOptions: CdcSourceRecord[]
  dsOptions: DatasourceOption[]
  levelOptions: SupAlertLevelRecord[]
}>()

const emit = defineEmits<{
  saved: []
}>()

const RULE_TYPES = [
  { value: 'CDC_CONDITION', label: '可视化条件组' },
  { value: 'CDC_EXPR', label: '安全表达式' },
  { value: 'CDC_WINDOW', label: '滑动时间窗' },
  { value: 'SQL_SCHEDULE', label: '定时 SQL 巡检' }
] as const

const CONDITION_OPS = [
  { value: 'CHANGED', label: '字段发生变更' },
  { value: 'FROM_TO', label: '从旧值变为新值' },
  { value: 'EQ', label: '等于 (=)' },
  { value: 'NE', label: '不等于 (!=)' },
  { value: 'GT', label: '大于 (>)' },
  { value: 'GTE', label: '大于等于 (>=)' },
  { value: 'LT', label: '小于 (<)' },
  { value: 'LTE', label: '小于等于 (<=)' },
  { value: 'CONTAINS', label: '包含文本' },
  { value: 'IS_NULL', label: '为空' },
  { value: 'NOT_NULL', label: '非空' },
  { value: 'IN', label: '属于集合(逗号分隔)' },
  { value: 'DELTA_ABS_GT', label: '绝对变动幅度超过' },
  { value: 'DELTA_PCT_GT', label: '变动百分比超过(%)' }
]

const EXPR_SNIPPETS = [
  { label: '字段变更', code: "#changed('config_value')" },
  { label: '删除事件', code: "op == 'DELETE'" },
  { label: '增幅超 30%', code: "#deltaPct('amount') > 30" },
  { label: '数值大于阈值', code: "#num(after['amount']) > 10000" }
]

const RESOLVE_SNIPPETS = [
  { label: '账号已重新启用', code: "after['disabled'] == false" },
  { label: '状态恢复正常', code: "after['status'] == 'NORMAL'" },
  { label: '记录已删除', code: "op == 'DELETE'" },
  { label: '数值回到阈值内', code: "#num(after['amount']) <= 10000" }
]

const SQL_CRON_PRESETS = [
  { label: '每 5 分钟', value: '0 */5 * * * ?' },
  { label: '每 15 分钟', value: '0 */15 * * * ?' },
  { label: '每小时整点', value: '0 0 * * * ?' },
  { label: '每日凌晨 1 点', value: '0 0 1 * * ?' }
]

interface CondRow {
  field: string
  operator: string
  fromValue: string
  value: string
}

const visible = ref(false)
const isEdit = ref(false)
const saving = ref(false)

const form = reactive({
  id: '',
  ruleCode: '',
  ruleName: '',
  ruleType: 'CDC_CONDITION',
  sourceId: '',
  dsId: 'DEFAULT',
  opList: ['UPDATE'] as string[],
  severity: 'ORANGE',
  silenceMinutes: 5,
  messageTemplate: '',
  notifyInApp: true,
  notifyWebhookUrl: '',
  cronExpression: '0 */15 * * * ?',
  autoResolve: false,
  resolveExpr: '',
  enabled: true,
  remark: '',
  condLogic: 'AND' as 'AND' | 'OR',
  conditions: [{ field: '', operator: 'CHANGED', fromValue: '', value: '' }] as CondRow[],
  expression: "#changed('status')",
  windowSeconds: 300,
  thresholdCount: 5,
  groupByField: '',
  sqlText: '',
  sqlThresholdMode: 'ROW_COUNT_GT',
  sqlThresholdValue: 0
})

const selectedLevelMeta = computed<SupAlertLevelRecord | null>(
  () => props.levelOptions.find((lv) => lv.levelCode === form.severity) || null
)

const supportsAutoResolve = computed(() => form.ruleType !== 'CDC_WINDOW')
const supportsResolveExpr = computed(() => form.ruleType === 'CDC_CONDITION' || form.ruleType === 'CDC_EXPR')

function handleLevelChange(code: string) {
  if (isEdit.value) return
  const lv = props.levelOptions.find((item) => item.levelCode === code)
  if (!lv) return
  form.silenceMinutes = lv.defaultSilenceMinutes
  form.notifyInApp = lv.notifyInApp
}

function openAdd() {
  isEdit.value = false
  const defaultLv = props.levelOptions.find((lv) => lv.levelCode === 'ORANGE') || props.levelOptions[0]
  Object.assign(form, {
    id: '',
    ruleCode: '',
    ruleName: '',
    ruleType: 'CDC_CONDITION',
    sourceId: props.sourceOptions[0]?.id || '',
    dsId: 'DEFAULT',
    opList: ['UPDATE'],
    severity: defaultLv?.levelCode || 'ORANGE',
    silenceMinutes: defaultLv?.defaultSilenceMinutes ?? 5,
    messageTemplate: '目标表 ${table}（主键 ${pk}）发生 ${op}，变更字段：${changedFields}',
    notifyInApp: defaultLv ? defaultLv.notifyInApp : true,
    notifyWebhookUrl: '',
    cronExpression: '0 */15 * * * ?',
    autoResolve: false,
    resolveExpr: '',
    enabled: true,
    remark: '',
    condLogic: 'AND',
    conditions: [{ field: '', operator: 'CHANGED', fromValue: '', value: '' }],
    expression: "op == 'DELETE' || #changed('config_value')",
    windowSeconds: 300,
    thresholdCount: 5,
    groupByField: '',
    sqlText: 'SELECT id, username FROM sys_user WHERE disabled = true',
    sqlThresholdMode: 'ROW_COUNT_GT',
    sqlThresholdValue: 0
  })
  visible.value = true
}

function openEdit(row: SupRuleRecord) {
  isEdit.value = true
  let parsed: Record<string, unknown>
  try {
    parsed = JSON.parse(row.configJson || '{}')
  } catch {
    parsed = {}
  }
  const conds: CondRow[] =
    Array.isArray(parsed.conditions) && parsed.conditions.length
      ? parsed.conditions.map((c: Record<string, unknown>) => ({
          field: String(c.field || ''),
          operator: String(c.operator || 'EQ'),
          fromValue: String(c.fromValue || ''),
          value: String(c.value || '')
        }))
      : [{ field: '', operator: 'CHANGED', fromValue: '', value: '' }]

  Object.assign(form, {
    id: row.id,
    ruleCode: row.ruleCode,
    ruleName: row.ruleName,
    ruleType: row.ruleType,
    sourceId: row.sourceId || '',
    dsId: row.dsId || 'DEFAULT',
    opList: row.opTypes ? row.opTypes.split(',').filter(Boolean) : ['INSERT', 'UPDATE', 'DELETE'],
    severity: row.severity || 'ORANGE',
    silenceMinutes: row.silenceMinutes ?? 5,
    messageTemplate: row.messageTemplate || '',
    notifyInApp: row.notifyInApp,
    notifyWebhookUrl: row.notifyWebhookUrl || '',
    cronExpression: row.cronExpression || '',
    autoResolve: Boolean(row.autoResolve),
    resolveExpr: row.resolveExpr || '',
    enabled: row.enabled,
    remark: row.remark || '',
    condLogic: parsed.logic === 'OR' ? 'OR' : 'AND',
    conditions: conds,
    expression: String(parsed.expression || ''),
    windowSeconds: Number(parsed.windowSeconds || 300),
    thresholdCount: Number(parsed.thresholdCount || 5),
    groupByField: String(parsed.groupByField || ''),
    sqlText: String(parsed.sql || ''),
    sqlThresholdMode: String(parsed.thresholdMode || 'ROW_COUNT_GT'),
    sqlThresholdValue: Number(parsed.thresholdValue ?? 0)
  })
  visible.value = true
}

function addConditionRow() {
  form.conditions.push({ field: '', operator: 'EQ', fromValue: '', value: '' })
}

function removeConditionRow(idx: number) {
  if (form.conditions.length <= 1) return
  form.conditions.splice(idx, 1)
}

function appendExprSnippet(code: string) {
  form.expression = form.expression.trim() ? `${form.expression.trim()} && ${code}` : code
}

function buildConfigJson(): string {
  if (form.ruleType === 'CDC_CONDITION') {
    const valid = form.conditions.filter((c) => c.field.trim())
    return JSON.stringify({ logic: form.condLogic, conditions: valid })
  }
  if (form.ruleType === 'CDC_EXPR') {
    return JSON.stringify({ expression: form.expression.trim() })
  }
  if (form.ruleType === 'CDC_WINDOW') {
    return JSON.stringify({
      windowSeconds: form.windowSeconds,
      thresholdCount: form.thresholdCount,
      groupByField: form.groupByField.trim()
    })
  }
  return JSON.stringify({
    sql: form.sqlText.trim(),
    thresholdMode: form.sqlThresholdMode,
    thresholdValue: form.sqlThresholdValue
  })
}

async function submitForm() {
  if (!form.ruleCode.trim() || !form.ruleName.trim()) {
    ElMessage.warning('请填写规则编码和规则名称')
    return
  }
  saving.value = true
  try {
    const payload = {
      id: form.id,
      ruleCode: form.ruleCode.trim(),
      ruleName: form.ruleName.trim(),
      ruleType: form.ruleType,
      sourceId: form.ruleType === 'SQL_SCHEDULE' ? '' : form.sourceId,
      dsId: form.dsId,
      opTypes: form.opList.join(','),
      configJson: buildConfigJson(),
      severity: form.severity,
      silenceMinutes: form.silenceMinutes,
      messageTemplate: form.messageTemplate.trim(),
      notifyInApp: form.notifyInApp,
      notifyWebhookUrl: form.notifyWebhookUrl.trim(),
      cronExpression: form.ruleType === 'SQL_SCHEDULE' ? form.cronExpression.trim() : '',
      autoResolve: supportsAutoResolve.value ? form.autoResolve : false,
      resolveExpr:
        supportsAutoResolve.value && supportsResolveExpr.value && form.autoResolve
          ? form.resolveExpr.trim()
          : '',
      enabled: form.enabled,
      remark: form.remark.trim()
    }
    if (isEdit.value) {
      await updateSupRuleApi(payload)
    } else {
      await saveSupRuleApi(payload)
    }
    ElMessage.success('保存成功')
    visible.value = false
    emit('saved')
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '保存失败')
  } finally {
    saving.value = false
  }
}

defineExpose({ openAdd, openEdit })
</script>

<template>
  <el-drawer
    v-model="visible"
    :title="isEdit ? '编辑监督规则' : '新增监督规则'"
    size="min(780px, 92vw)"
    destroy-on-close
  >
    <el-form label-width="126px" class="rule-form">
      <div class="form-row-2">
        <el-form-item label="规则编码" required>
          <el-input v-model="form.ruleCode" :disabled="isEdit" placeholder="如：rule_order_amount" />
        </el-form-item>
        <el-form-item label="规则名称" required>
          <el-input v-model="form.ruleName" placeholder="如：核心金额异常篡改预警" />
        </el-form-item>
      </div>

      <el-form-item label="规则模式" required>
        <el-radio-group v-model="form.ruleType">
          <el-radio-button v-for="t in RULE_TYPES" :key="t.value" :value="t.value">
            {{ t.label }}
          </el-radio-button>
        </el-radio-group>
      </el-form-item>

      <template v-if="form.ruleType !== 'SQL_SCHEDULE'">
        <div class="form-row-2">
          <el-form-item label="绑定采集源" required>
            <el-select v-model="form.sourceId" placeholder="请选择 CDC 采集源" style="width: 100%">
              <el-option
                v-for="s in sourceOptions"
                :key="s.id"
                :label="`${s.sourceName}（${s.tableName}）`"
                :value="s.id"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="监听事件">
            <el-checkbox-group v-model="form.opList">
              <el-checkbox value="INSERT">新增</el-checkbox>
              <el-checkbox value="UPDATE">修改</el-checkbox>
              <el-checkbox value="DELETE">删除</el-checkbox>
            </el-checkbox-group>
          </el-form-item>
        </div>
      </template>

      <div v-if="form.ruleType === 'CDC_CONDITION'" class="rule-section">
        <div class="section-head">
          <strong>可视化变更条件组</strong>
          <el-radio-group v-model="form.condLogic">
            <el-radio value="AND">同时满足全部 (AND)</el-radio>
            <el-radio value="OR">满足任意一条 (OR)</el-radio>
          </el-radio-group>
        </div>
        <div v-for="(c, idx) in form.conditions" :key="idx" class="cond-row">
          <el-input v-model="c.field" placeholder="字段名，如 disabled" style="width: 155px" />
          <el-select v-model="c.operator" style="width: 175px">
            <el-option v-for="op in CONDITION_OPS" :key="op.value" :label="op.label" :value="op.value" />
          </el-select>
          <el-input
            v-if="c.operator === 'FROM_TO'"
            v-model="c.fromValue"
            placeholder="旧值"
            style="width: 105px"
          />
          <el-input
            v-if="c.operator !== 'CHANGED' && c.operator !== 'IS_NULL' && c.operator !== 'NOT_NULL'"
            v-model="c.value"
            :placeholder="c.operator === 'FROM_TO' ? '新值' : '比较阈值'"
            style="flex: 1"
          />
          <el-button
            link
            type="danger"
            :disabled="form.conditions.length <= 1"
            @click="removeConditionRow(idx)"
          >
            移除
          </el-button>
        </div>
        <el-button plain @click="addConditionRow">+ 添加判定条件</el-button>
      </div>

      <div v-if="form.ruleType === 'CDC_EXPR'" class="rule-section">
        <div class="section-head">
          <strong>安全沙箱表达式（返回布尔值 true 时触发预警）</strong>
        </div>
        <el-input
          v-model="form.expression"
          type="textarea"
          :rows="3"
          placeholder="可用变量：op、table、pk、before['字段']、after['字段']；内置函数：#changed('字段')、#num(v)、#abs(v)、#deltaPct('字段')"
        />
        <div class="snippet-row">
          <span class="snippet-label">快捷插入：</span>
          <button
            v-for="s in EXPR_SNIPPETS"
            :key="s.label"
            type="button"
            class="chip-btn"
            @click="appendExprSnippet(s.code)"
          >
            {{ s.label }}
          </button>
        </div>
      </div>

      <div v-if="form.ruleType === 'CDC_WINDOW'" class="rule-section">
        <div class="section-head">
          <strong>滑动时间窗频次检测（防批量删改/误操作）</strong>
        </div>
        <div class="form-row-2">
          <el-form-item label="窗口时长(秒)">
            <el-input-number v-model="form.windowSeconds" :min="5" :max="86400" />
          </el-form-item>
          <el-form-item label="触发阈值(次)">
            <el-input-number v-model="form.thresholdCount" :min="1" :max="10000" />
          </el-form-item>
        </div>
        <el-form-item label="统计分组字段">
          <el-input
            v-model="form.groupByField"
            placeholder="留空表示按全表统计；填写如 update_by 或 org_id 可按维度分别计数"
          />
        </el-form-item>
      </div>

      <div v-if="form.ruleType === 'SQL_SCHEDULE'" class="rule-section">
        <div class="section-head">
          <strong>定时只读 SQL 巡检配置</strong>
        </div>
        <el-form-item label="目标数据源">
          <el-select v-model="form.dsId" style="width: 100%">
            <el-option label="默认主数据源" value="DEFAULT" />
            <el-option
              v-for="ds in dsOptions"
              :key="ds.id"
              :label="`${ds.dsName}（${ds.dbType}）`"
              :value="ds.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="检测 SQL" required>
          <el-input
            v-model="form.sqlText"
            type="textarea"
            :rows="4"
            placeholder="仅允许只读 SELECT / WITH 查询语句"
          />
        </el-form-item>
        <div class="form-row-2">
          <el-form-item label="触发判定策略">
            <el-select v-model="form.sqlThresholdMode" style="width: 100%">
              <el-option label="结果行数大于阈值" value="ROW_COUNT_GT" />
              <el-option label="结果行数大于等于阈值" value="ROW_COUNT_GTE" />
              <el-option label="首行首列数值大于阈值" value="FIRST_VALUE_GT" />
              <el-option label="首行首列数值小于阈值" value="FIRST_VALUE_LT" />
            </el-select>
          </el-form-item>
          <el-form-item label="比较阈值">
            <el-input-number v-model="form.sqlThresholdValue" :precision="2" />
          </el-form-item>
        </div>
        <el-form-item label="巡检 Cron">
          <el-input
            v-model="form.cronExpression"
            placeholder="6 位 Cron，如 0 */15 * * * ?（留空则仅手动巡检）"
          />
          <div class="snippet-row">
            <button
              v-for="p in SQL_CRON_PRESETS"
              :key="p.value"
              type="button"
              class="chip-btn"
              @click="form.cronExpression = p.value"
            >
              {{ p.label }}
            </button>
          </div>
        </el-form-item>
      </div>

      <div class="form-row-2">
        <el-form-item label="报警等级" required>
          <el-select v-model="form.severity" style="width: 100%" @change="handleLevelChange">
            <el-option
              v-for="lv in levelOptions"
              :key="lv.levelCode"
              :label="lv.levelName"
              :value="lv.levelCode"
            >
              <div class="opt-level-row">
                <span class="opt-level">
                  <span class="opt-dot" :style="{ background: lv.colorHex }" />
                  <span>{{ lv.levelName }}</span>
                </span>
                <span class="opt-sla">{{ formatSlaDuration(lv.slaMinutes) }}</span>
              </div>
            </el-option>
          </el-select>
        </el-form-item>
        <el-form-item label="静默去重(分)">
          <el-input-number v-model="form.silenceMinutes" :min="0" :max="1440" />
        </el-form-item>
      </div>

      <div
        v-if="selectedLevelMeta"
        class="level-policy-hint"
        :style="{ '--lv-color': selectedLevelMeta.colorHex }"
      >
        <span class="pill-dot" :style="{ background: selectedLevelMeta.colorHex }" />
        <span>
          <strong>{{ selectedLevelMeta.levelName }}</strong>
          策略：处置时限 {{ formatSlaDuration(selectedLevelMeta.slaMinutes) }}
          <template v-if="selectedLevelMeta.handlerRoles.length || selectedLevelMeta.handlerUsers.length">
            · 分管：{{
              [
                ...selectedLevelMeta.handlerRoles.map((r) => r.name),
                ...selectedLevelMeta.handlerUsers.map((u) => u.name)
              ].join('、')
            }}
          </template>
          <template v-else>· 全部有权人员可处置</template>
          <template v-if="selectedLevelMeta.notifyWebhookUrl">· 已配置该级专属群机器人</template>
        </span>
      </div>

      <el-form-item label="预警文案模板">
        <el-input
          v-model="form.messageTemplate"
          type="textarea"
          :rows="2"
          placeholder="支持占位符：${table}、${pk}、${op}、${changedFields}、${after.字段}、${before.字段}"
        />
      </el-form-item>

      <div class="form-row-2">
        <el-form-item label="推送站内通知">
          <el-switch v-model="form.notifyInApp" />
        </el-form-item>
        <el-form-item label="保存后立即启用">
          <el-switch v-model="form.enabled" />
        </el-form-item>
      </div>

      <div v-if="supportsAutoResolve" class="rule-section">
        <div class="section-head">
          <strong>自动解除预警策略</strong>
          <el-switch v-model="form.autoResolve" />
        </div>
        <div class="auto-resolve-hint">
          <template v-if="form.ruleType === 'SQL_SCHEDULE'">
            开启后，下次定时或手动复检未再命中异常阈值时，系统将自动解除该规则下所有待处理预警。
          </template>
          <template v-else>
            开启后，同一条数据记录后续变更恢复正常（或满足下方恢复表达式）时，系统将自动解除对应的待处理预警。
          </template>
        </div>
        <template v-if="form.autoResolve && supportsResolveExpr">
          <el-input
            v-model="form.resolveExpr"
            placeholder="选填：自定义恢复表达式（留空则默认同主键再次变更且不再命中触发条件时自动解除）"
            clearable
          />
          <div class="snippet-row">
            <span class="snippet-label">常用恢复条件：</span>
            <button
              v-for="s in RESOLVE_SNIPPETS"
              :key="s.label"
              type="button"
              class="chip-btn"
              @click="form.resolveExpr = s.code"
            >
              {{ s.label }}
            </button>
          </div>
        </template>
      </div>

      <el-form-item label="群机器人地址">
        <el-input
          v-model="form.notifyWebhookUrl"
          placeholder="选填：钉钉 / 企业微信 / 飞书 Webhook 回调 URL"
        />
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submitForm">保存</el-button>
    </template>
  </el-drawer>
</template>

<style lang="scss" scoped>
.form-row-2 {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}
.rule-section {
  margin-bottom: 18px;
  padding: 14px 16px;
  border-radius: var(--slim-radius);
  background: var(--slim-bg-subtle);
  border: 1px solid var(--slim-border);
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.section-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  font-size: 13.5px;
  color: var(--slim-text-primary);
}
.cond-row {
  display: flex;
  align-items: center;
  gap: 8px;
}
.snippet-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 4px;
}
.snippet-label {
  font-size: 12.5px;
  color: var(--slim-text-muted);
}
.auto-resolve-hint {
  font-size: 12.5px;
  line-height: 1.5;
  color: var(--slim-text-secondary);
}
.chip-btn {
  padding: 3px 10px;
  border-radius: 99px;
  border: 1px solid var(--slim-border-strong);
  background: var(--slim-bg-surface);
  color: var(--slim-text-secondary);
  font-size: 12px;
  cursor: pointer;
  transition: all 0.15s ease;
}
.chip-btn:hover {
  border-color: var(--slim-primary);
  color: var(--slim-primary);
  background: var(--slim-primary-soft);
}
.pill-dot,
.opt-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  flex-shrink: 0;
}
.opt-level {
  display: inline-flex;
  align-items: center;
  gap: 7px;
}
.opt-level-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}
.opt-sla {
  font-size: 12px;
  color: var(--slim-text-muted);
}
.level-policy-hint {
  margin: -6px 0 14px 126px;
  padding: 7px 12px;
  border-radius: var(--slim-radius);
  border-left: 3px solid var(--lv-color, var(--slim-primary));
  background: color-mix(in srgb, var(--lv-color, var(--slim-primary)) 7%, var(--slim-bg-subtle));
  font-size: 12.5px;
  color: var(--slim-text-secondary);
  display: flex;
  align-items: center;
  gap: 8px;
}
</style>
