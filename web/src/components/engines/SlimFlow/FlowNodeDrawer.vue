<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import SlimDictSelect from '@/components/common/SlimDictSelect.vue'
import SlimDialogPicker from '@/components/common/SlimDialogPicker.vue'
import SlimOrgTreeSelect from '@/components/common/SlimOrgTreeSelect.vue'
import {
  createDefaultButtons,
  type ApproverRuleItem,
  type ConditionRule,
  type FlowGraphNode,
  type FlowTreeNode,
  type FlowVarSchema
} from '@/api/flow'

const props = withDefaults(
  defineProps<{
    modelValue: boolean
    node: FlowTreeNode | FlowGraphNode | null
    variables?: FlowVarSchema[]
  }>(),
  {
    variables: () => []
  }
)

const emit = defineEmits<{
  (e: 'update:modelValue', val: boolean): void
  (e: 'saved'): void
}>()

const activeTab = ref('approver')

const draft = reactive<FlowTreeNode>({
  nodeCode: '',
  nodeName: '',
  type: 'APPROVE',
  approveMode: 'OR',
  passRatio: 100,
  selectMode: 'AUTO',
  emptyStrategy: 'ADMIN_FALLBACK',
  fallbackUserIds: [],
  autoSkipSameApprover: false,
  approverRules: [],
  buttons: [],
  ccRules: [],
  sendNotice: true,
  priority: 1,
  isDefault: false,
  condition: { logic: 'AND', rules: [] }
})

watch(
  () => [props.modelValue, props.node] as const,
  ([visible, node]) => {
    if (!visible || !node) return
    activeTab.value = 'approver'
    const cloned: FlowTreeNode = JSON.parse(JSON.stringify(node))
    Object.assign(draft, {
      nodeCode: cloned.nodeCode || '',
      nodeName: cloned.nodeName || '',
      type: cloned.type,
      approveMode: cloned.approveMode || 'OR',
      passRatio: cloned.passRatio ?? 100,
      selectMode: cloned.selectMode || 'AUTO',
      emptyStrategy: cloned.emptyStrategy || 'ADMIN_FALLBACK',
      fallbackUserIds: cloned.fallbackUserIds || [],
      autoSkipSameApprover: Boolean(cloned.autoSkipSameApprover),
      approverRules: cloned.approverRules?.length ? cloned.approverRules : [],
      buttons: cloned.buttons?.length ? cloned.buttons : createDefaultButtons(),
      ccRules: cloned.ccRules?.length ? cloned.ccRules : [],
      sendNotice: cloned.sendNotice !== false,
      priority: cloned.priority ?? 1,
      isDefault: Boolean(cloned.isDefault),
      condition: cloned.condition || { logic: 'AND', rules: [] }
    })
  },
  { immediate: true }
)

const RULE_TYPE_OPTIONS = [
  { label: '指定成员', value: 'USER' },
  { label: '指定角色', value: 'ROLE' },
  { label: '指定机构', value: 'ORG' },
  { label: '发起人本人', value: 'STARTER' },
  { label: '发起人部门（含上下级）', value: 'STARTER_ORG' },
  { label: '上一节点部门（含上下级）', value: 'PREV_ORG' },
  { label: '变量动态指定', value: 'VAR_USER' },
  { label: '提交时手动自选', value: 'SELF_SELECT' }
]

const CC_RULE_TYPE_OPTIONS = RULE_TYPE_OPTIONS.filter((opt) => opt.value !== 'SELF_SELECT')

const COND_OP_OPTIONS = [
  { label: '等于 (=)', value: 'EQ' },
  { label: '不等于 (!=)', value: 'NEQ' },
  { label: '大于 (>)', value: 'GT' },
  { label: '大于等于 (>=)', value: 'GTE' },
  { label: '小于 (<)', value: 'LT' },
  { label: '小于等于 (<=)', value: 'LTE' },
  { label: '包含', value: 'CONTAINS' },
  { label: '属于列表 (IN)', value: 'IN' },
  { label: '为空', value: 'IS_EMPTY' },
  { label: '非空', value: 'IS_NOT_EMPTY' }
]

const drawerTitle = computed(() => {
  if (!props.node) return '节点配置'
  if (props.node.type === 'START') return '发起人节点配置'
  if (props.node.type === 'APPROVE') return '审批节点配置'
  if (props.node.type === 'CC') return '抄送节点配置'
  if (props.node.type === 'CONDITION_BRANCH') return '条件分支配置'
  return '节点配置'
})

function addRule(target: ApproverRuleItem[]) {
  target.push({
    op: 'OR',
    type: 'ROLE',
    userIds: [],
    roleIds: [],
    orgIds: [],
    relation: 'SAME',
    level: 0,
    varKey: ''
  })
}

function getTargetRuleOptions(nodeType?: string) {
  return nodeType === 'CC' ? CC_RULE_TYPE_OPTIONS : RULE_TYPE_OPTIONS
}

function showSetOperator(nodeType?: string, idx = 0) {
  return nodeType === 'APPROVE' && idx > 0
}

function addCondRule() {
  if (!draft.condition) draft.condition = { logic: 'AND', rules: [] }
  const firstVar = props.variables?.[0]?.key || 'days'
  draft.condition.rules.push({ field: firstVar, op: 'GT', value: '' })
}

function getVarSchema(field: string): FlowVarSchema | undefined {
  return props.variables?.find((v) => v.key === field)
}

function handleSave() {
  if (!props.node) return
  props.node.nodeName = draft.nodeName.trim() || props.node.nodeName
  if (props.node.type === 'APPROVE') {
    props.node.approveMode = draft.approveMode
    props.node.passRatio = draft.passRatio
    props.node.selectMode = draft.selectMode
    props.node.emptyStrategy = draft.emptyStrategy
    props.node.fallbackUserIds = [...(draft.fallbackUserIds || [])]
    props.node.autoSkipSameApprover = draft.autoSkipSameApprover
    props.node.approverRules = JSON.parse(JSON.stringify(draft.approverRules || []))
    props.node.buttons = JSON.parse(JSON.stringify(draft.buttons || []))
  } else if (props.node.type === 'CC') {
    props.node.ccRules = JSON.parse(JSON.stringify(draft.ccRules || []))
    props.node.sendNotice = draft.sendNotice
  } else if (props.node.type === 'CONDITION_BRANCH' && 'condition' in props.node) {
    props.node.priority = draft.priority
    props.node.condition = JSON.parse(JSON.stringify(draft.condition || { logic: 'AND', rules: [] }))
  }
  emit('saved')
  emit('update:modelValue', false)
}
</script>

<template>
  <el-drawer
    :model-value="modelValue"
    :title="drawerTitle"
    size="540px"
    @update:model-value="(v: boolean) => emit('update:modelValue', v)"
  >
    <el-form label-position="top">
      <el-form-item label="节点名称" required>
        <el-input v-model="draft.nodeName" placeholder="请输入节点显示名称" />
      </el-form-item>

      <!-- 审批节点 / 抄送节点共用规则渲染 -->
      <template v-if="draft.type === 'APPROVE'">
        <el-tabs v-model="activeTab">
          <el-tab-pane label="审批人规则" name="approver">
            <div class="rule-head">
              <span class="rule-tip">支持多条规则按顺序做 并集(OR) / 交集(AND) / 排除(NOT) 集合运算</span>
              <el-button type="primary" plain @click="addRule(draft.approverRules!)">+ 添加规则</el-button>
            </div>
            <div v-for="(rule, idx) in draft.approverRules" :key="idx" class="rule-card">
              <div class="rule-row">
                <el-select v-if="showSetOperator(draft.type, idx)" v-model="rule.op" style="width: 92px">
                  <el-option label="并集 OR" value="OR" />
                  <el-option label="交集 AND" value="AND" />
                  <el-option label="排除 NOT" value="NOT" />
                </el-select>
                <el-tag v-else type="info" effect="light">初始集</el-tag>
                <el-select v-model="rule.type" style="flex: 1">
                  <el-option
                    v-for="opt in getTargetRuleOptions(draft.type)"
                    :key="opt.value"
                    :label="opt.label"
                    :value="opt.value"
                  />
                </el-select>
                <el-button link type="danger" @click="draft.approverRules!.splice(idx, 1)">删除</el-button>
              </div>

              <div v-if="rule.type === 'USER'" class="rule-sub">
                <SlimDialogPicker
                  v-model="rule.userIds"
                  code="picker:user"
                  multiple
                  placeholder="选择指定审批成员"
                />
              </div>
              <div v-else-if="rule.type === 'ROLE'" class="rule-sub">
                <SlimDictSelect
                  v-model="rule.roleIds"
                  dict-type="dyn_role_list"
                  multiple
                  placeholder="选择指定角色"
                />
              </div>
              <div v-else-if="rule.type === 'ORG'" class="rule-sub rule-grid">
                <SlimOrgTreeSelect
                  :model-value="rule.orgIds?.[0] || ''"
                  placeholder="选择指定机构"
                  @update:model-value="
                    (v: string | string[]) => (rule.orgIds = Array.isArray(v) ? v : v ? [v] : [])
                  "
                />
                <SlimDictSelect
                  v-model="rule.roleIds"
                  dict-type="dyn_role_list"
                  multiple
                  placeholder="限定角色（可选）"
                />
              </div>
              <div
                v-else-if="rule.type === 'STARTER_ORG' || rule.type === 'PREV_ORG'"
                class="rule-sub rule-grid"
              >
                <el-select v-model="rule.relation" placeholder="相对层级">
                  <el-option label="本部门" value="SAME" />
                  <el-option label="上级部门" value="UP" />
                  <el-option label="下级部门" value="DOWN" />
                </el-select>
                <el-input-number
                  v-if="rule.relation !== 'SAME'"
                  v-model="rule.level"
                  :min="1"
                  :max="6"
                  style="width: 100%"
                />
                <SlimDictSelect
                  v-model="rule.roleIds"
                  dict-type="dyn_role_list"
                  multiple
                  placeholder="叠加角色过滤（可选）"
                />
              </div>
              <div v-else-if="rule.type === 'VAR_USER'" class="rule-sub">
                <el-input v-model="rule.varKey" placeholder="输入变量键名，如 approverId" />
              </div>
            </div>
          </el-tab-pane>

          <el-tab-pane label="审批方式" name="mode">
            <el-form-item label="多人审批模式">
              <el-radio-group v-model="draft.approveMode">
                <el-radio-button value="OR">或签（一人通过）</el-radio-button>
                <el-radio-button value="AND">会签（全票通过）</el-radio-button>
                <el-radio-button value="RATIO">按比例票签</el-radio-button>
              </el-radio-group>
            </el-form-item>
            <el-form-item v-if="draft.approveMode === 'RATIO'" label="通过比例（%）">
              <el-input-number v-model="draft.passRatio" :min="1" :max="100" style="width: 160px" />
            </el-form-item>
            <el-form-item label="指定方式">
              <el-radio-group v-model="draft.selectMode">
                <el-radio-button value="AUTO">系统自动分配</el-radio-button>
                <el-radio-button value="PRE_SELECT">提交前预览/自选</el-radio-button>
              </el-radio-group>
            </el-form-item>
            <el-form-item label="审批人为空时兜底策略">
              <el-select v-model="draft.emptyStrategy" style="width: 100%">
                <el-option label="转交兜底人 / 系统管理员" value="ADMIN_FALLBACK" />
                <el-option label="自动通过进入下一节点" value="AUTO_PASS" />
                <el-option label="阻断提交并报错提醒" value="BLOCK_ERROR" />
              </el-select>
            </el-form-item>
            <el-form-item
              v-if="draft.emptyStrategy === 'ADMIN_FALLBACK'"
              label="指定兜底人（留空则默认管理员）"
            >
              <SlimDialogPicker
                v-model="draft.fallbackUserIds"
                code="picker:user"
                multiple
                placeholder="选择兜底处理人"
              />
            </el-form-item>
            <el-form-item label="与上一环节办理人相同时自动跳过">
              <el-switch v-model="draft.autoSkipSameApprover" />
            </el-form-item>
          </el-tab-pane>

          <el-tab-pane label="操作按钮" name="buttons">
            <div v-for="btn in draft.buttons" :key="btn.code" class="btn-config-row">
              <el-switch v-model="btn.visible" :disabled="btn.code === 'AGREE'" />
              <el-input v-model="btn.label" style="width: 120px" />
              <el-input v-model="btn.defaultComment" placeholder="默认常用审批意见（可选）" style="flex: 1" />
            </div>
          </el-tab-pane>
        </el-tabs>
      </template>

      <!-- 抄送节点 -->
      <template v-else-if="draft.type === 'CC'">
        <div class="rule-head">
          <span class="rule-tip">流程流经本节点时自动写入抄送记录并继续向下流转</span>
          <el-button type="primary" plain @click="addRule(draft.ccRules!)">+ 添加抄送人</el-button>
        </div>
        <div v-for="(rule, idx) in draft.ccRules" :key="idx" class="rule-card">
          <div class="rule-row">
            <el-select v-model="rule.type" style="flex: 1">
              <el-option
                v-for="opt in getTargetRuleOptions(draft.type)"
                :key="opt.value"
                :label="opt.label"
                :value="opt.value"
              />
            </el-select>
            <el-button link type="danger" @click="draft.ccRules!.splice(idx, 1)">删除</el-button>
          </div>
          <div v-if="rule.type === 'USER'" class="rule-sub">
            <SlimDialogPicker v-model="rule.userIds" code="picker:user" multiple placeholder="选择抄送成员" />
          </div>
          <div v-else-if="rule.type === 'ROLE'" class="rule-sub">
            <SlimDictSelect
              v-model="rule.roleIds"
              dict-type="dyn_role_list"
              multiple
              placeholder="选择抄送角色"
            />
          </div>
          <div v-else-if="rule.type === 'ORG'" class="rule-sub rule-grid">
            <SlimOrgTreeSelect
              :model-value="rule.orgIds?.[0] || ''"
              placeholder="选择指定机构"
              @update:model-value="
                (v: string | string[]) => (rule.orgIds = Array.isArray(v) ? v : v ? [v] : [])
              "
            />
            <SlimDictSelect
              v-model="rule.roleIds"
              dict-type="dyn_role_list"
              multiple
              placeholder="限定角色（可选）"
            />
          </div>
          <div v-else-if="rule.type === 'STARTER_ORG' || rule.type === 'PREV_ORG'" class="rule-sub rule-grid">
            <el-select v-model="rule.relation" placeholder="相对层级">
              <el-option label="本部门" value="SAME" />
              <el-option label="上级部门" value="UP" />
              <el-option label="下级部门" value="DOWN" />
            </el-select>
            <el-input-number
              v-if="rule.relation !== 'SAME'"
              v-model="rule.level"
              :min="1"
              :max="6"
              style="width: 100%"
            />
            <SlimDictSelect
              v-model="rule.roleIds"
              dict-type="dyn_role_list"
              multiple
              placeholder="叠加角色过滤（可选）"
            />
          </div>
          <div v-else-if="rule.type === 'VAR_USER'" class="rule-sub">
            <el-input v-model="rule.varKey" placeholder="输入变量键名，如 ccUserId" />
          </div>
        </div>
        <el-form-item label="自动推送站内信提醒" style="margin-top: 12px">
          <el-switch v-model="draft.sendNotice" />
        </el-form-item>
      </template>

      <!-- 条件分支 -->
      <template v-else-if="draft.type === 'CONDITION_BRANCH'">
        <el-alert
          v-if="draft.isDefault"
          type="info"
          :closable="false"
          title="当前分支为默认兜底分支，当其他同级条件均不满足时自动进入本分支。"
        />
        <template v-else>
          <el-form-item label="条件匹配逻辑">
            <el-radio-group v-model="draft.condition!.logic">
              <el-radio-button value="AND">满足全部条件（且）</el-radio-button>
              <el-radio-button value="OR">满足任一条件（或）</el-radio-button>
            </el-radio-group>
          </el-form-item>
          <div class="rule-head">
            <span class="rule-tip">按流程变量安全比较，禁止脚本注入</span>
            <el-button type="primary" plain @click="addCondRule">+ 添加条件</el-button>
          </div>
          <div v-for="(cr, idx) in draft.condition!.rules" :key="idx" class="rule-card">
            <div class="rule-row">
              <el-select
                v-if="variables?.length"
                v-model="cr.field"
                filterable
                allow-create
                placeholder="变量名"
                style="width: 140px"
              >
                <el-option
                  v-for="v in variables"
                  :key="v.key"
                  :label="`${v.label} (${v.key})`"
                  :value="v.key"
                />
              </el-select>
              <el-input v-else v-model="cr.field" placeholder="变量名如 days" style="width: 130px" />

              <el-select v-model="cr.op" style="width: 128px">
                <el-option
                  v-for="op in COND_OP_OPTIONS"
                  :key="op.value"
                  :label="op.label"
                  :value="op.value"
                />
              </el-select>

              <template v-if="cr.op !== 'IS_EMPTY' && cr.op !== 'IS_NOT_EMPTY'">
                <SlimDictSelect
                  v-if="getVarSchema(cr.field)?.dictType"
                  :model-value="String(cr.value ?? '')"
                  :dict-type="getVarSchema(cr.field)!.dictType!"
                  style="flex: 1"
                  @update:model-value="(v) => (cr.value = Array.isArray(v) ? v.join(',') : v)"
                />
                <el-input
                  v-else
                  v-model="(cr as ConditionRule).value as any"
                  placeholder="比较值"
                  style="flex: 1"
                />
              </template>
              <el-button link type="danger" @click="draft.condition!.rules.splice(idx, 1)">删除</el-button>
            </div>
          </div>
        </template>
      </template>

      <!-- 发起人节点 -->
      <template v-else-if="draft.type === 'START'">
        <el-alert
          type="info"
          :closable="false"
          title="发起人节点代表流程起点，可在左侧基础设置中配置流程标题模板、单据挂载方式与分支变量。"
        />
      </template>
    </el-form>

    <template #footer>
      <el-button @click="emit('update:modelValue', false)">取消</el-button>
      <el-button type="primary" @click="handleSave">保存</el-button>
    </template>
  </el-drawer>
</template>

<style lang="scss" scoped>
.rule-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 10px;
}
.rule-tip {
  font-size: 12.5px;
  color: var(--slim-text-muted);
}
.rule-card {
  padding: 12px;
  border-radius: var(--slim-radius);
  border: 1px solid var(--slim-border);
  background: var(--slim-bg-subtle);
  margin-bottom: 10px;
}
.rule-row {
  display: flex;
  align-items: center;
  gap: 8px;
}
.rule-sub {
  margin-top: 10px;
}
.rule-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
}
.btn-config-row {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 0;
  border-bottom: 1px solid var(--slim-border);
}
</style>
