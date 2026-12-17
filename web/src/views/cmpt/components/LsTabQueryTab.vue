<script setup lang="ts">
import type { LstabFieldConfig, ResourceFieldRecord } from '@/api/cmpt'
import type { DictTypeRecord } from '@/api/system'
import { parseStaticOptions } from './lstabDesignerUtils'

defineProps<{
  queryFields: LstabFieldConfig[]
  currentResFields: ResourceFieldRecord[]
  dictTypeOptions: DictTypeRecord[]
}>()

const emit = defineEmits<{
  addQuery: []
  fieldPicked: [row: LstabFieldConfig, fieldName: string]
  editStaticOptions: [row: LstabFieldConfig]
}>()
</script>

<template>
  <div class="sub-toolbar">
    <span class="sub-tip">配置列表顶部搜索栏控件与匹配方式，所有查询条件均受服务端白名单安全校验。</span>
    <el-button type="primary" @click="emit('addQuery')">+ 新增查询条件</el-button>
  </div>

  <div class="designer-table-card">
    <el-table :data="queryFields" stripe style="width: 100%">
      <el-table-column label="字段名" width="185">
        <template #default="{ row }">
          <el-select
            v-model="row.fieldName"
            filterable
            allow-create
            style="width: 100%"
            @change="(val: string) => emit('fieldPicked', row, val)"
          >
            <el-option
              v-for="rf in currentResFields"
              :key="rf.fieldName"
              :label="rf.fieldName"
              :value="rf.fieldName"
            >
              <div class="opt-pair">
                <span class="slim-mono">{{ rf.fieldName }}</span>
                <span class="opt-code">{{ rf.fieldLabel }}</span>
              </div>
            </el-option>
          </el-select>
        </template>
      </el-table-column>
      <el-table-column label="标签名" width="135">
        <template #default="{ row }">
          <el-input v-model="row.label" placeholder="条件名称" />
        </template>
      </el-table-column>
      <el-table-column label="运算符" width="155">
        <template #default="{ row }">
          <el-select v-model="row.queryOp" style="width: 100%">
            <el-option label="包含 (LIKE)" value="LIKE" />
            <el-option label="等于 (=)" value="EQ" />
            <el-option label="不等于 (!=)" value="NE" />
            <el-option label="前缀匹配" value="LEFT_LIKE" />
            <el-option label="区间 (BETWEEN)" value="BETWEEN" />
            <el-option label="多选 (IN)" value="IN" />
            <el-option label="大于等于 (>=)" value="GTE" />
            <el-option label="小于等于 (<=)" value="LTE" />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column label="控件类型" width="145">
        <template #default="{ row }">
          <el-select v-model="row.controlType" style="width: 100%">
            <el-option label="文本输入" value="INPUT" />
            <el-option label="字典下拉" value="DICT_SELECT" />
            <el-option label="机构树选择" value="ORG_SELECT" />
            <el-option label="静态下拉" value="SELECT" />
            <el-option label="日期" value="DATE" />
            <el-option label="日期区间" value="DATE_RANGE" />
            <el-option label="时间区间" value="DATETIME_RANGE" />
            <el-option label="数值区间" value="NUMBER_RANGE" />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column label="字典 / 选项" width="165">
        <template #default="{ row }">
          <el-button
            v-if="row.controlType === 'SELECT'"
            link
            type="primary"
            @click="emit('editStaticOptions', row)"
          >
            {{
              parseStaticOptions(row.staticOptions).length
                ? `已配 ${parseStaticOptions(row.staticOptions).length} 项`
                : '配置静态选项'
            }}
          </el-button>
          <el-select
            v-else
            v-model="row.dictType"
            clearable
            filterable
            placeholder="可选字典"
            style="width: 100%"
          >
            <el-option v-for="d in dictTypeOptions" :key="d.dictType" :label="d.dictName" :value="d.dictType">
              <div class="opt-pair">
                <span>{{ d.dictName }}</span>
                <span class="opt-code">{{ d.dictType }}</span>
              </div>
            </el-option>
          </el-select>
        </template>
      </el-table-column>
      <el-table-column label="占位提示" min-width="150">
        <template #default="{ row }">
          <el-input v-model="row.placeholder" placeholder="输入提示文字" />
        </template>
      </el-table-column>
      <el-table-column label="显示" width="60" align="center">
        <template #default="{ row }">
          <el-checkbox v-model="row.visible" />
        </template>
      </el-table-column>
      <el-table-column label="操作" width="80" fixed="right" align="center">
        <template #default="{ $index }">
          <el-button link type="danger" @click="queryFields.splice($index, 1)">删除</el-button>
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
.opt-pair {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}
.opt-code {
  font-size: 12px;
  color: var(--slim-text-muted);
  font-family: Consolas, monospace;
}
</style>
