<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  simulateLstabRulesApi,
  type LstabFieldConfig,
  type LstabFilterConfig,
  type LstabRuleConfig,
  type ResourceFieldRecord,
  type RuleSimulateResult
} from '@/api/cmpt'
import type { OrgTreeNode } from '@/api/system'
import SlimDialogPicker from '@/components/common/SlimDialogPicker.vue'
import {
  FILTER_OP_OPTIONS,
  RULE_VAR_CHIPS,
  TAG_COLOR_OPTIONS,
  parseFilterConditions,
  parseOrgIds,
  parseStaticOptions,
  type FilterCondItem,
  type StaticOptionItem
} from './lstabDesignerUtils'

const props = defineProps<{
  currentResFields: ResourceFieldRecord[]
  orgTreeOptions: OrgTreeNode[]
  columns: LstabFieldConfig[]
}>()

// 1. 静态枚举选项可视化编辑
const staticOptVisible = ref(false)
const staticOptTarget = ref<LstabFieldConfig | null>(null)
const staticOptRows = ref<StaticOptionItem[]>([])

function openStaticOptions(col: LstabFieldConfig) {
  staticOptTarget.value = col
  const parsed = parseStaticOptions(col.staticOptions)
  staticOptRows.value = parsed.length
    ? parsed
    : [
        { label: '正常', value: 'false', tagType: 'success' },
        { label: '已禁用', value: 'true', tagType: 'danger' }
      ]
  staticOptVisible.value = true
}

function saveStaticOptions() {
  if (!staticOptTarget.value) return
  const cleaned = staticOptRows.value
    .filter((r) => r.label.trim() || r.value.trim())
    .map((r) => ({
      label: r.label.trim() || r.value.trim(),
      value: r.value.trim(),
      tagType: r.tagType || 'info'
    }))
  staticOptTarget.value.staticOptions = cleaned.length ? JSON.stringify(cleaned) : ''
  if (cleaned.length && staticOptTarget.value.renderType === 'TEXT') {
    staticOptTarget.value.renderType = 'TAG'
  }
  staticOptVisible.value = false
}

// 2. 快捷筛选条件可视化编辑
const filterCondVisible = ref(false)
const filterCondTarget = ref<LstabFilterConfig | null>(null)
const filterCondRows = ref<FilterCondItem[]>([])

function openFilterConds(flt: LstabFilterConfig) {
  filterCondTarget.value = flt
  const parsed = parseFilterConditions(flt.conditionsJson)
  filterCondRows.value = parsed.length
    ? parsed
    : [{ field: props.currentResFields[0]?.fieldName || '', op: 'EQ', value: '' }]
  filterCondVisible.value = true
}

function saveFilterConds() {
  if (!filterCondTarget.value) return
  const cleaned = filterCondRows.value
    .filter((r) => r.field.trim())
    .map((r) => {
      const rawVal = r.value.trim()
      let val: unknown = rawVal
      if (r.op === 'IN') {
        val = rawVal
          .split(',')
          .map((s) => s.trim())
          .filter(Boolean)
      } else if (rawVal === 'true') {
        val = true
      } else if (rawVal === 'false') {
        val = false
      }
      return { field: r.field.trim(), op: r.op || 'EQ', value: val }
    })
  filterCondTarget.value.conditionsJson = JSON.stringify(cleaned)
  filterCondVisible.value = false
}

// 3. 数据权限：自定机构树选择弹窗
const ruleOrgVisible = ref(false)
const ruleOrgTarget = ref<LstabRuleConfig | null>(null)
const ruleOrgSelected = ref<string[]>([])

function openRuleOrgs(rule: LstabRuleConfig) {
  ruleOrgTarget.value = rule
  ruleOrgSelected.value = parseOrgIds(rule.customOrgIds)
  ruleOrgVisible.value = true
}

function saveRuleOrgs() {
  if (ruleOrgTarget.value) {
    ruleOrgTarget.value.customOrgIds = JSON.stringify(ruleOrgSelected.value)
  }
  ruleOrgVisible.value = false
}

// 4. 数据权限：结构化条件编辑弹窗
const ruleCondVisible = ref(false)
const ruleCondTarget = ref<LstabRuleConfig | null>(null)
const ruleCondRows = ref<FilterCondItem[]>([])

function openRuleConds(rule: LstabRuleConfig) {
  ruleCondTarget.value = rule
  const parsed = parseFilterConditions(rule.conditionsJson)
  ruleCondRows.value = parsed.length
    ? parsed
    : [{ field: props.currentResFields[0]?.fieldName || '', op: 'EQ', value: '#{user.orgId}' }]
  ruleCondVisible.value = true
}

function saveRuleConds() {
  if (!ruleCondTarget.value) return
  const cleaned = ruleCondRows.value
    .filter((r) => r.field.trim())
    .map((r) => ({
      field: r.field.trim(),
      op: r.op || 'EQ',
      value:
        r.op === 'IN'
          ? r.value
              .split(',')
              .map((s) => s.trim())
              .filter(Boolean)
          : r.value.trim()
    }))
  ruleCondTarget.value.conditionsJson = JSON.stringify(cleaned)
  ruleCondVisible.value = false
}

// 5. 数据权限：模拟验权弹窗
const simulateVisible = ref(false)
const simModelId = ref('')
const simUserId = ref('')
const simLoading = ref(false)
const simResult = ref<RuleSimulateResult | null>(null)

function openSimulate(modelId?: string) {
  if (!modelId) {
    ElMessage.warning('请先保存列表模型后再执行模拟验权')
    return
  }
  simModelId.value = modelId
  simResult.value = null
  simulateVisible.value = true
}

async function runSimulate() {
  if (!simModelId.value || !simUserId.value) {
    ElMessage.warning('请先选择需要模拟验权的用户')
    return
  }
  simLoading.value = true
  try {
    simResult.value = await simulateLstabRulesApi(simModelId.value, simUserId.value)
  } catch (err: any) {
    if (err?.message) ElMessage.error(err.message)
    else if (err?.code !== 401) ElMessage.error('模拟验权失败')
  } finally {
    simLoading.value = false
  }
}

defineExpose({
  openStaticOptions,
  openFilterConds,
  openRuleOrgs,
  openRuleConds,
  openSimulate
})
</script>

<template>
  <!-- 静态选项可视化配置弹窗 -->
  <el-dialog
    v-model="staticOptVisible"
    :title="`配置静态选项 · ${staticOptTarget?.label || staticOptTarget?.fieldName || ''}`"
    width="640px"
  >
    <div class="mini-dialog-tip">
      用于把原始键值翻译为中文或彩色标签（若已绑定系统字典，优先使用字典项）。
    </div>
    <el-table :data="staticOptRows" stripe style="width: 100%">
      <el-table-column label="显示文本" min-width="140">
        <template #default="{ row }">
          <el-input v-model="row.label" placeholder="如：正常" />
        </template>
      </el-table-column>
      <el-table-column label="对应键值" min-width="130">
        <template #default="{ row }">
          <el-input v-model="row.value" placeholder="如：false / 1" />
        </template>
      </el-table-column>
      <el-table-column label="标签颜色" width="145">
        <template #default="{ row }">
          <el-select v-model="row.tagType" style="width: 100%">
            <el-option v-for="c in TAG_COLOR_OPTIONS" :key="c.value" :label="c.label" :value="c.value">
              <span class="color-opt">
                <span class="color-dot" :style="{ background: c.color }" />
                <span>{{ c.label }}</span>
              </span>
            </el-option>
          </el-select>
        </template>
      </el-table-column>
      <el-table-column label="效果预览" width="105" align="center">
        <template #default="{ row }">
          <el-tag :type="(row.tagType || 'info') as any" effect="light">{{ row.label || '预览' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="70" align="center">
        <template #default="{ $index }">
          <el-button link type="danger" @click="staticOptRows.splice($index, 1)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
    <div style="margin-top: 10px">
      <el-button
        type="primary"
        plain
        @click="staticOptRows.push({ label: '', value: '', tagType: 'primary' })"
      >
        + 新增选项
      </el-button>
    </div>
    <template #footer>
      <el-button @click="staticOptVisible = false">取消</el-button>
      <el-button type="primary" @click="saveStaticOptions">保存</el-button>
    </template>
  </el-dialog>

  <!-- 快捷筛选条件可视化配置弹窗 -->
  <el-dialog
    v-model="filterCondVisible"
    :title="`配置筛选条件 · ${filterCondTarget?.label || ''}`"
    width="640px"
  >
    <div class="mini-dialog-tip">多条条件之间为「并且（AND）」关系；清空所有条件表示不过滤（全部数据）。</div>
    <el-table :data="filterCondRows" stripe style="width: 100%">
      <el-table-column label="字段名" min-width="175">
        <template #default="{ row }">
          <el-select v-model="row.field" filterable allow-create placeholder="选择字段" style="width: 100%">
            <el-option
              v-for="rf in currentResFields"
              :key="rf.fieldName"
              :label="`${rf.fieldLabel} (${rf.fieldName})`"
              :value="rf.fieldName"
            />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column label="匹配方式" width="160">
        <template #default="{ row }">
          <el-select v-model="row.op" style="width: 100%">
            <el-option v-for="op in FILTER_OP_OPTIONS" :key="op.value" :label="op.label" :value="op.value" />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column label="匹配值" min-width="150">
        <template #default="{ row }">
          <el-input v-model="row.value" placeholder="如：false / 研发部门" />
        </template>
      </el-table-column>
      <el-table-column label="操作" width="70" align="center">
        <template #default="{ $index }">
          <el-button link type="danger" @click="filterCondRows.splice($index, 1)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
    <div style="margin-top: 10px">
      <el-button
        type="primary"
        plain
        @click="filterCondRows.push({ field: currentResFields[0]?.fieldName || '', op: 'EQ', value: '' })"
      >
        + 新增条件
      </el-button>
    </div>
    <template #footer>
      <el-button @click="filterCondVisible = false">取消</el-button>
      <el-button type="primary" @click="saveFilterConds">保存</el-button>
    </template>
  </el-dialog>

  <!-- 数据权限：自定机构树选择弹窗 -->
  <el-dialog v-model="ruleOrgVisible" title="指定可见机构范围" width="520px">
    <div class="mini-dialog-tip">勾选该规则允许查看的机构节点（多选），运行时将按机构关联列自动过滤。</div>
    <el-tree-select
      v-model="ruleOrgSelected"
      :data="orgTreeOptions"
      :props="{ label: 'orgName', value: 'id', children: 'children' }"
      multiple
      check-strictly
      show-checkbox
      default-expand-all
      placeholder="请选择允许访问的机构"
      style="width: 100%"
    />
    <template #footer>
      <el-button @click="ruleOrgVisible = false">取消</el-button>
      <el-button type="primary" @click="saveRuleOrgs">保存</el-button>
    </template>
  </el-dialog>

  <!-- 数据权限：结构化条件编辑弹窗 -->
  <el-dialog
    v-model="ruleCondVisible"
    :title="`配置数据权限条件 · ${ruleCondTarget?.ruleName || ''}`"
    width="680px"
  >
    <div class="mini-dialog-tip">
      支持在匹配值中使用上下文变量：
      <span v-for="v in RULE_VAR_CHIPS" :key="v.val" class="var-chip">
        {{ v.label }}:
        <code>{{ v.val }}</code>
      </span>
    </div>
    <el-table :data="ruleCondRows" stripe style="width: 100%">
      <el-table-column label="字段名" min-width="175">
        <template #default="{ row }">
          <el-select v-model="row.field" filterable allow-create placeholder="选择字段" style="width: 100%">
            <el-option
              v-for="rf in currentResFields"
              :key="rf.fieldName"
              :label="`${rf.fieldLabel} (${rf.fieldName})`"
              :value="rf.fieldName"
            />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column label="匹配方式" width="155">
        <template #default="{ row }">
          <el-select v-model="row.op" style="width: 100%">
            <el-option v-for="op in FILTER_OP_OPTIONS" :key="op.value" :label="op.label" :value="op.value" />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column label="匹配值 / 上下文变量" min-width="180">
        <template #default="{ row }">
          <el-input v-model="row.value" placeholder="如：#{user.orgId} 或固定值" />
        </template>
      </el-table-column>
      <el-table-column label="操作" width="70" align="center">
        <template #default="{ $index }">
          <el-button link type="danger" @click="ruleCondRows.splice($index, 1)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
    <div style="margin-top: 10px">
      <el-button
        type="primary"
        plain
        @click="
          ruleCondRows.push({ field: currentResFields[0]?.fieldName || '', op: 'EQ', value: '#{user.orgId}' })
        "
      >
        + 新增条件
      </el-button>
    </div>
    <template #footer>
      <el-button @click="ruleCondVisible = false">取消</el-button>
      <el-button type="primary" @click="saveRuleConds">保存</el-button>
    </template>
  </el-dialog>

  <!-- 数据权限：模拟验权弹窗 -->
  <el-dialog v-model="simulateVisible" title="数据权限模拟验权" width="760px" destroy-on-close>
    <div class="mini-dialog-tip">
      模拟指定用户访问当前列表时实际命中的规则与可见条数（验证的是已保存的规则配置）。
    </div>
    <div class="sim-pick-bar">
      <div style="flex: 1">
        <SlimDialogPicker v-model="simUserId" code="picker:user" placeholder="点击选择测试用户..." />
      </div>
      <el-button type="primary" :loading="simLoading" @click="runSimulate">执行验权</el-button>
    </div>

    <div v-if="simResult" class="sim-result-box">
      <div class="sim-summary-grid">
        <div class="sim-kv">
          <span class="sim-k">模拟用户：</span>
          <strong>{{ simResult.realName }}（{{ simResult.username }}）</strong>
          <span v-if="simResult.orgName" class="sim-org">· {{ simResult.orgName }}</span>
        </div>
        <div class="sim-kv">
          <span class="sim-k">用户角色：</span>
          <el-tag
            v-for="rn in simResult.roleNames"
            :key="rn"
            type="info"
            effect="light"
            style="margin-right: 6px"
          >
            {{ rn }}
          </el-tag>
          <span v-if="!simResult.roleNames.length" class="sim-muted">无角色</span>
        </div>
        <div class="sim-kv">
          <span class="sim-k">裁决结果：</span>
          <el-tag
            :type="simResult.denyAll ? 'danger' : simResult.bypassed ? 'success' : 'primary'"
            effect="light"
          >
            {{ simResult.denyAll ? '全部拦截' : simResult.bypassed ? '放行全部' : '按规则过滤' }}
          </el-tag>
          <span class="sim-total">
            可见共
            <strong>{{ simResult.visibleTotal }}</strong>
            条
          </span>
        </div>
        <div class="sim-kv">
          <span class="sim-k">规则说明：</span>
          <span>{{ simResult.summary }}</span>
        </div>
      </div>

      <div v-if="simResult.sampleRows.length" style="margin-top: 12px">
        <div class="sim-sub-title">可见数据样本（前 {{ simResult.sampleRows.length }} 条）</div>
        <el-table :data="simResult.sampleRows" border stripe max-height="240" style="width: 100%">
          <el-table-column
            v-for="col in columns.filter((c) => c.visible).slice(0, 6)"
            :key="col.fieldName"
            :prop="col.fieldName"
            :label="col.label || col.fieldName"
            min-width="110"
            show-overflow-tooltip
          >
            <template #default="{ row }">
              <span>{{ row[col.fieldName + '__label'] ?? row[col.fieldName] ?? '-' }}</span>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>
    <template #footer>
      <el-button @click="simulateVisible = false">关闭</el-button>
    </template>
  </el-dialog>
</template>

<style lang="scss" scoped>
.mini-dialog-tip {
  margin-bottom: 12px;
  padding: 9px 12px;
  border-radius: var(--slim-radius);
  background: color-mix(in srgb, var(--slim-primary) 6%, var(--slim-bg-subtle));
  border-left: 3px solid var(--slim-primary);
  font-size: 12.5px;
  color: var(--slim-text-secondary);
}
.color-opt {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}
.color-dot {
  width: 10px;
  height: 10px;
  border-radius: 50%;
  display: inline-block;
}
.var-chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  margin-left: 8px;
  font-size: 12px;
}
.var-chip code {
  padding: 1px 5px;
  border-radius: 4px;
  background: var(--slim-bg-surface);
  color: var(--slim-primary);
  font-family: Consolas, monospace;
}
.sim-pick-bar {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 14px;
}
.sim-result-box {
  padding: 14px 16px;
  border-radius: var(--slim-radius);
  border: 1px solid var(--slim-border);
  background: var(--slim-bg-subtle);
}
.sim-summary-grid {
  display: flex;
  flex-direction: column;
  gap: 8px;
  font-size: 13.5px;
}
.sim-kv {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
}
.sim-k {
  color: var(--slim-text-muted);
  min-width: 72px;
}
.sim-org,
.sim-muted {
  color: var(--slim-text-muted);
}
.sim-total {
  margin-left: 10px;
  color: var(--slim-primary);
}
.sim-sub-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--slim-text-secondary);
  margin-bottom: 8px;
}
</style>
