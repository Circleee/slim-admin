<script setup lang="ts">
import { reactive, watch } from 'vue'
import SlimDictSelect from '@/components/common/SlimDictSelect.vue'
import type { ConditionRule, FlowGraphEdge, FlowVarSchema } from '@/api/flow'

const props = withDefaults(
  defineProps<{
    modelValue: boolean
    edge: FlowGraphEdge | null
    isGatewayEdge?: boolean
    variables?: FlowVarSchema[]
  }>(),
  {
    isGatewayEdge: false,
    variables: () => []
  }
)

const emit = defineEmits<{
  (e: 'update:modelValue', val: boolean): void
  (e: 'saved', edge: FlowGraphEdge): void
  (e: 'delete', edgeId: string): void
}>()

const draft = reactive<FlowGraphEdge>({
  id: '',
  source: '',
  target: '',
  label: '',
  priority: 1,
  isDefault: false,
  condition: { logic: 'AND', rules: [] }
})

const COND_OP_OPTIONS = [
  { label: '等于 (=)', value: 'EQ' },
  { label: '不等于 (≠)', value: 'NEQ' },
  { label: '大于 (>)', value: 'GT' },
  { label: '大于等于 (≥)', value: 'GTE' },
  { label: '小于 (<)', value: 'LT' },
  { label: '小于等于 (≤)', value: 'LTE' },
  { label: '包含', value: 'CONTAINS' },
  { label: '属于列表 (IN)', value: 'IN' },
  { label: '为空', value: 'IS_EMPTY' },
  { label: '非空', value: 'IS_NOT_EMPTY' }
]

watch(
  () => [props.modelValue, props.edge] as const,
  ([visible, edge]) => {
    if (!visible || !edge) return
    const cloned: FlowGraphEdge = JSON.parse(JSON.stringify(edge))
    Object.assign(draft, {
      id: cloned.id,
      source: cloned.source,
      target: cloned.target,
      label: cloned.label || '',
      priority: cloned.priority ?? 1,
      isDefault: Boolean(cloned.isDefault),
      condition: cloned.condition || { logic: 'AND', rules: [] }
    })
  },
  { immediate: true }
)

function addRule() {
  if (!draft.condition) draft.condition = { logic: 'AND', rules: [] }
  const firstVar = props.variables?.[0]?.key || 'days'
  draft.condition.rules.push({ field: firstVar, op: 'GT', value: '' })
}

function getVarSchema(field: string): FlowVarSchema | undefined {
  return props.variables?.find((v) => v.key === field)
}

function handleSave() {
  emit('saved', JSON.parse(JSON.stringify(draft)))
  emit('update:modelValue', false)
}

function handleDelete() {
  emit('delete', draft.id)
  emit('update:modelValue', false)
}
</script>

<template>
  <el-drawer
    :model-value="modelValue"
    title="连线与条件配置"
    size="500px"
    @update:model-value="(v: boolean) => emit('update:modelValue', v)"
  >
    <el-form label-position="top">
      <el-form-item label="连线标签">
        <el-input v-model="draft.label" placeholder="如：请假超过 3 天 / 同意" />
      </el-form-item>

      <template v-if="isGatewayEdge">
        <div class="gw-row">
          <el-form-item label="设为默认兜底分支">
            <el-switch v-model="draft.isDefault" />
          </el-form-item>
          <el-form-item v-if="!draft.isDefault" label="匹配优先级（越小越先）">
            <el-input-number v-model="draft.priority" :min="1" :max="99" />
          </el-form-item>
        </div>

        <el-alert
          v-if="draft.isDefault"
          type="info"
          :closable="false"
          title="默认分支：当该条件网关的其他出线均不满足时，自动沿此连线流转。"
        />

        <template v-else>
          <el-form-item label="多条件逻辑" style="margin-top: 12px">
            <el-radio-group v-model="draft.condition!.logic">
              <el-radio-button value="AND">满足全部（且）</el-radio-button>
              <el-radio-button value="OR">满足任一（或）</el-radio-button>
            </el-radio-group>
          </el-form-item>

          <div class="rule-head">
            <span class="rule-tip">白名单安全比较，不执行任意脚本</span>
            <el-button type="primary" plain @click="addRule">+ 添加条件</el-button>
          </div>

          <div v-for="(cr, idx) in draft.condition!.rules" :key="idx" class="rule-card">
            <div class="rule-row">
              <el-select
                v-if="variables?.length"
                v-model="cr.field"
                filterable
                allow-create
                placeholder="变量名"
                style="width: 135px"
              >
                <el-option
                  v-for="v in variables"
                  :key="v.key"
                  :label="`${v.label} (${v.key})`"
                  :value="v.key"
                />
              </el-select>
              <el-input v-else v-model="cr.field" placeholder="变量名如 days" style="width: 125px" />

              <el-select v-model="cr.op" style="width: 126px">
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

      <el-alert
        v-else
        type="info"
        :closable="false"
        title="普通顺序连线：节点办理通过后自动流转到下游节点。如需分支条件判断，请从左侧拖入「条件网关」。"
      />
    </el-form>

    <template #footer>
      <div class="drawer-foot">
        <el-button type="danger" plain @click="handleDelete">删除连线</el-button>
        <div class="foot-right">
          <el-button @click="emit('update:modelValue', false)">取消</el-button>
          <el-button type="primary" @click="handleSave">保存</el-button>
        </div>
      </div>
    </template>
  </el-drawer>
</template>

<style lang="scss" scoped>
.gw-row {
  display: flex;
  align-items: center;
  gap: 24px;
}
.rule-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}
.rule-tip {
  font-size: 12.5px;
  color: var(--slim-text-muted);
}
.rule-card {
  padding: 10px;
  border-radius: var(--slim-radius);
  border: 1px solid var(--slim-border);
  background: var(--slim-bg-subtle);
  margin-bottom: 8px;
}
.rule-row {
  display: flex;
  align-items: center;
  gap: 8px;
}
.drawer-foot {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.foot-right {
  display: flex;
  gap: 8px;
}
</style>
