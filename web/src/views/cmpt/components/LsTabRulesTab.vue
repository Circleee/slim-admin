<script setup lang="ts">
import type { LstabRuleConfig, ResourceFieldRecord } from '@/api/cmpt'
import type { RoleRecord } from '@/api/system'
import { DATA_SCOPE_OPTIONS, formatOpSymbol, parseFilterConditions, parseOrgIds } from './lstabDesignerUtils'

defineProps<{
  rules: LstabRuleConfig[]
  hasModelId: boolean
  roleOptions: RoleRecord[]
  currentResFields: ResourceFieldRecord[]
}>()

const emit = defineEmits<{
  addRule: []
  simulate: []
  editRuleOrgs: [row: LstabRuleConfig]
  editRuleConditions: [row: LstabRuleConfig]
}>()
</script>

<template>
  <div class="sub-toolbar">
    <span class="sub-tip">
      按角色与优先级控制列表行级可见范围；超级管理员自动放行全部数据，未配置任何启用规则时默认放行。
    </span>
    <div class="sub-actions">
      <el-button type="success" plain :disabled="!hasModelId" @click="emit('simulate')">模拟验权</el-button>
      <el-button type="primary" @click="emit('addRule')">+ 新增规则</el-button>
    </div>
  </div>

  <div class="designer-table-card">
    <el-table :data="rules" stripe style="width: 100%">
      <el-table-column label="规则名称" width="165">
        <template #default="{ row }">
          <el-input v-model="row.ruleName" placeholder="如：本机构可见" />
        </template>
      </el-table-column>
      <el-table-column label="适用角色" width="175">
        <template #default="{ row }">
          <el-select v-model="row.roleId" filterable style="width: 100%">
            <el-option label="默认兜底（未匹配角色）" value="" />
            <el-option v-for="role in roleOptions" :key="role.id" :label="role.roleName" :value="role.id" />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column label="优先级" width="96" align="center">
        <template #default="{ row }">
          <el-input-number v-model="row.priority" :min="0" :max="999" :controls="false" style="width: 72px" />
        </template>
      </el-table-column>
      <el-table-column label="规则模式" width="122">
        <template #default="{ row }">
          <el-select v-model="row.ruleMode" style="width: 100%">
            <el-option label="机构范围" value="ORG_SCOPE" />
            <el-option label="条件规则" value="CONDITIONS" />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column label="规则配置" min-width="310">
        <template #default="{ row }">
          <div v-if="row.ruleMode !== 'CONDITIONS'" class="rule-inline-cfg">
            <el-select v-model="row.dataScope" style="width: 132px">
              <el-option
                v-for="op in DATA_SCOPE_OPTIONS"
                :key="op.value"
                :label="op.label"
                :value="op.value"
              />
            </el-select>
            <el-button v-if="row.dataScope === '2'" type="primary" plain @click="emit('editRuleOrgs', row)">
              指定机构 ({{ parseOrgIds(row.customOrgIds).length }})
            </el-button>
            <el-select
              v-if="row.dataScope === '2' || row.dataScope === '3' || row.dataScope === '4'"
              v-model="row.orgColumn"
              filterable
              allow-create
              placeholder="机构列"
              style="width: 120px"
            >
              <el-option
                v-for="rf in currentResFields"
                :key="rf.fieldName"
                :label="rf.fieldName"
                :value="rf.fieldName"
              />
            </el-select>
            <el-select
              v-if="row.dataScope === '5'"
              v-model="row.userColumn"
              filterable
              allow-create
              placeholder="本人列"
              style="width: 120px"
            >
              <el-option
                v-for="rf in currentResFields"
                :key="rf.fieldName"
                :label="rf.fieldName"
                :value="rf.fieldName"
              />
            </el-select>
          </div>
          <div v-else class="cond-summary-cell">
            <template v-if="parseFilterConditions(row.conditionsJson).length">
              <el-tag
                v-for="(c, idx) in parseFilterConditions(row.conditionsJson)"
                :key="idx"
                type="primary"
                effect="light"
                class="slim-mono"
              >
                {{ c.field }} {{ formatOpSymbol(c.op) }} {{ c.value }}
              </el-tag>
            </template>
            <el-tag v-else type="info" effect="light">未配置条件</el-tag>
            <el-button link type="primary" @click="emit('editRuleConditions', row)">配置条件</el-button>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="停用" width="66" align="center">
        <template #default="{ row }">
          <el-checkbox v-model="row.disabled" />
        </template>
      </el-table-column>
      <el-table-column label="操作" width="74" fixed="right" align="center">
        <template #default="{ $index }">
          <el-button link type="danger" @click="rules.splice($index, 1)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
  </div>
</template>

<style lang="scss" scoped>
.sub-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
  padding: 10px 14px;
  border-radius: var(--slim-radius);
  border: 1px solid color-mix(in srgb, var(--slim-primary) 16%, var(--slim-border));
  border-left: 3px solid var(--slim-primary);
  background: linear-gradient(
    90deg,
    color-mix(in srgb, var(--slim-primary) 6%, var(--slim-bg-surface)),
    var(--slim-bg-subtle)
  );
}
.sub-tip {
  font-size: 13px;
  color: var(--slim-text-secondary);
}
.sub-actions {
  display: flex;
  gap: 8px;
  flex-shrink: 0;
}
.designer-table-card {
  border: 1px solid var(--slim-border);
  border-radius: var(--slim-radius);
  overflow: hidden;
}
.designer-table-card :deep(.el-table th.el-table__cell) {
  background: color-mix(in srgb, var(--slim-primary) 6%, var(--slim-bg-subtle)) !important;
  color: var(--slim-text-primary);
  font-weight: 600;
}
.designer-table-card :deep(.el-table__body tr:hover > td.el-table__cell) {
  background: color-mix(in srgb, var(--slim-primary) 4%, var(--slim-bg-surface)) !important;
}
.cond-summary-cell {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
}
.rule-inline-cfg {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}
</style>
