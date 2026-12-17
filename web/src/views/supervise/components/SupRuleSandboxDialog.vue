<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  fetchCdcEventPage,
  simulateSupRuleApi,
  type RuleEvalResult,
  type SupRuleRecord
} from '@/api/supervise'

const RULE_TYPE_LABELS: Record<string, { label: string; tagType: string }> = {
  CDC_CONDITION: { label: '可视化条件组', tagType: 'primary' },
  CDC_EXPR: { label: '安全表达式', tagType: 'warning' },
  CDC_WINDOW: { label: '滑动时间窗', tagType: 'danger' },
  SQL_SCHEDULE: { label: '定时 SQL 巡检', tagType: 'success' }
}

const visible = ref(false)
const running = ref(false)
const rule = ref<SupRuleRecord | null>(null)
const simOp = ref('UPDATE')
const simPk = ref('10002')
const simBeforeText = ref(
  '{\n  "disabled": false,\n  "org_code": "SZ01",\n  "username": "admin_sz",\n  "real_name": "林志远"\n}'
)
const simAfterText = ref(
  '{\n  "disabled": true,\n  "org_code": "SZ02",\n  "username": "admin_sz",\n  "real_name": "林志远"\n}'
)
const result = ref<RuleEvalResult | null>(null)

function ruleTypeMeta(t: string) {
  return RULE_TYPE_LABELS[t] || { label: t, tagType: 'info' }
}

function prettyJson(raw: string): string {
  try {
    return JSON.stringify(JSON.parse(raw || '{}'), null, 2)
  } catch {
    return raw || '{}'
  }
}

function open(target: SupRuleRecord) {
  rule.value = target
  result.value = null
  simOp.value = target.opTypes?.includes('UPDATE') ? 'UPDATE' : target.opTypes?.split(',')[0] || 'UPDATE'
  visible.value = true
}

async function loadLatestRealEvent() {
  if (!rule.value?.sourceId) {
    ElMessage.info('当前规则未绑定 CDC 采集源')
    return
  }
  try {
    const res = await fetchCdcEventPage({ sourceId: rule.value.sourceId, pageNum: 1, pageSize: 1 })
    const latest = res.records?.[0]
    if (!latest) {
      ElMessage.info('该采集源尚无历史变更事件，可直接编辑下方模拟数据试跑')
      return
    }
    simOp.value = latest.opType
    simPk.value = latest.pkValue || '1'
    simBeforeText.value = prettyJson(latest.beforeJson)
    simAfterText.value = prettyJson(latest.afterJson)
    ElMessage.success('已载入最近一条真实变更快照')
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '拉取事件失败')
  }
}

async function runSandbox() {
  if (!rule.value) return
  let beforeObj: Record<string, unknown> = {}
  let afterObj: Record<string, unknown> = {}
  if (rule.value.ruleType !== 'SQL_SCHEDULE') {
    try {
      beforeObj = JSON.parse(simBeforeText.value || '{}')
      afterObj = JSON.parse(simAfterText.value || '{}')
    } catch {
      ElMessage.warning('变更前/变更后模拟数据需为合法 JSON 格式')
      return
    }
  }
  running.value = true
  try {
    result.value = await simulateSupRuleApi({
      ruleType: rule.value.ruleType,
      ruleName: rule.value.ruleName,
      opTypes: rule.value.opTypes,
      configJson: rule.value.configJson,
      severity: rule.value.severity,
      messageTemplate: rule.value.messageTemplate,
      dsId: rule.value.dsId,
      sampleTable: rule.value.sourceName || 'sample_table',
      sampleOp: simOp.value,
      samplePk: simPk.value,
      before: beforeObj,
      after: afterObj
    })
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '试跑失败')
  } finally {
    running.value = false
  }
}

defineExpose({ open })
</script>

<template>
  <el-dialog
    v-model="visible"
    :title="`规则试跑沙箱 · ${rule?.ruleName || ''}`"
    width="780px"
    destroy-on-close
  >
    <div v-if="rule" class="sim-body">
      <div class="sim-top">
        <div class="sim-meta">
          <el-tag :type="ruleTypeMeta(rule.ruleType).tagType as any" effect="light">
            {{ ruleTypeMeta(rule.ruleType).label }}
          </el-tag>
          <span class="muted-txt">试跑不会产生真实预警或污染线上窗口计数</span>
        </div>
        <div class="sim-btns">
          <el-button v-if="rule.ruleType !== 'SQL_SCHEDULE'" @click="loadLatestRealEvent">
            载入最近真实事件
          </el-button>
          <el-button type="primary" :loading="running" @click="runSandbox">执行试跑</el-button>
        </div>
      </div>

      <template v-if="rule.ruleType !== 'SQL_SCHEDULE'">
        <div class="sim-inputs-row">
          <el-select v-model="simOp" style="width: 150px">
            <el-option label="新增 INSERT" value="INSERT" />
            <el-option label="修改 UPDATE" value="UPDATE" />
            <el-option label="删除 DELETE" value="DELETE" />
          </el-select>
          <el-input v-model="simPk" placeholder="模拟主键值" style="width: 200px" />
        </div>
        <div class="sim-json-grid">
          <div class="json-col">
            <div class="json-label">变更前快照（before JSON）</div>
            <el-input v-model="simBeforeText" type="textarea" :rows="6" class="mono-input" />
          </div>
          <div class="json-col">
            <div class="json-label">变更后快照（after JSON）</div>
            <el-input v-model="simAfterText" type="textarea" :rows="6" class="mono-input" />
          </div>
        </div>
      </template>

      <div v-if="result" class="sim-result" :class="result.matched ? 'hit' : 'miss'">
        <div class="sim-res-head">
          <strong>{{ result.matched ? '命中规则 — 将触发预警' : '未命中规则 — 正常放行' }}</strong>
        </div>
        <div v-if="result.matched" class="sim-rendered">
          <div>
            <strong>预警标题：</strong>
            {{ result.renderedTitle }}
          </div>
          <div>
            <strong>预警摘要：</strong>
            {{ result.renderedSummary }}
          </div>
        </div>
        <div class="trace-list">
          <div class="trace-title">规则判定轨迹：</div>
          <div v-for="(line, idx) in result.hitTrace" :key="idx" class="trace-line slim-mono">
            {{ line }}
          </div>
        </div>
      </div>
    </div>
    <template #footer>
      <el-button @click="visible = false">关闭</el-button>
    </template>
  </el-dialog>
</template>

<style lang="scss" scoped>
.muted-txt {
  color: var(--slim-text-muted);
  font-size: 13px;
}
.sim-body {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.sim-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}
.sim-meta {
  display: flex;
  align-items: center;
  gap: 10px;
}
.sim-btns {
  display: flex;
  gap: 8px;
}
.sim-inputs-row {
  display: flex;
  gap: 10px;
}
.sim-json-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}
.json-label {
  font-size: 12.5px;
  font-weight: 600;
  color: var(--slim-text-secondary);
  margin-bottom: 6px;
}
.mono-input :deep(textarea) {
  font-family: var(--slim-font-mono);
  font-size: 12.5px;
}
.sim-result {
  padding: 12px 14px;
  border-radius: var(--slim-radius);
  border: 1px solid var(--slim-border);
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.sim-result.hit {
  background: color-mix(in srgb, var(--slim-danger) 8%, transparent);
  border-color: color-mix(in srgb, var(--slim-danger) 35%, transparent);
}
.sim-result.miss {
  background: var(--slim-success-soft);
  border-color: transparent;
}
.sim-res-head {
  font-size: 14px;
  color: var(--slim-text-primary);
}
.sim-rendered {
  font-size: 13px;
  color: var(--slim-text-secondary);
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.trace-title {
  font-size: 12.5px;
  font-weight: 600;
  color: var(--slim-text-secondary);
  margin-bottom: 4px;
}
.trace-line {
  font-size: 12.5px;
  line-height: 1.65;
  color: var(--slim-text-primary);
}
</style>
