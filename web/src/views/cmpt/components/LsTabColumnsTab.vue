<script setup lang="ts">
import type { LstabFieldConfig, ResourceFieldRecord } from '@/api/cmpt'
import type { DictTypeRecord } from '@/api/system'
import { moveItem, parseStaticOptions } from './lstabDesignerUtils'

defineProps<{
  columns: LstabFieldConfig[]
  currentResFields: ResourceFieldRecord[]
  dictTypeOptions: DictTypeRecord[]
}>()

const emit = defineEmits<{
  importColumns: []
  addColumn: []
  editStaticOptions: [row: LstabFieldConfig]
}>()
</script>

<template>
  <div class="sub-toolbar">
    <span class="sub-tip">可为任意列绑定系统字典或自定义静态选项，运行时自动翻译为中文或彩色状态标签。</span>
    <div class="sub-actions">
      <el-button type="primary" plain @click="emit('importColumns')">从资源导入全部字段</el-button>
      <el-button type="primary" @click="emit('addColumn')">+ 新增列</el-button>
    </div>
  </div>

  <div class="designer-table-card">
    <el-table :data="columns" stripe style="width: 100%">
      <el-table-column label="字段名" width="180">
        <template #default="{ row }">
          <el-select
            v-model="row.fieldName"
            filterable
            allow-create
            placeholder="选择字段"
            style="width: 100%"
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
      <el-table-column label="列标题" min-width="135">
        <template #default="{ row }">
          <el-input v-model="row.label" placeholder="列标题" />
        </template>
      </el-table-column>
      <el-table-column label="列宽" width="88">
        <template #default="{ row }">
          <el-input v-model="row.width" placeholder="自适应" />
        </template>
      </el-table-column>
      <el-table-column label="对齐" width="112">
        <template #default="{ row }">
          <el-select v-model="row.align" style="width: 100%">
            <el-option label="左对齐" value="left" />
            <el-option label="居中" value="center" />
            <el-option label="右对齐" value="right" />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column label="渲染类型" width="132">
        <template #default="{ row }">
          <el-select v-model="row.renderType" style="width: 100%">
            <el-option label="纯文本" value="TEXT" />
            <el-option label="彩色标签" value="TAG" />
            <el-option label="日期时间" value="DATETIME" />
            <el-option label="日期" value="DATE" />
            <el-option label="数值" value="NUMBER" />
            <el-option label="超链接" value="LINK" />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column label="绑定字典" width="155">
        <template #default="{ row }">
          <el-select v-model="row.dictType" clearable filterable placeholder="不绑定" style="width: 100%">
            <el-option v-for="d in dictTypeOptions" :key="d.dictType" :label="d.dictName" :value="d.dictType">
              <div class="opt-pair">
                <span>{{ d.dictName }}</span>
                <span class="opt-code">{{ d.dictType }}</span>
              </div>
            </el-option>
          </el-select>
        </template>
      </el-table-column>
      <el-table-column label="静态选项" width="116" align="center">
        <template #default="{ row }">
          <el-button
            v-if="parseStaticOptions(row.staticOptions).length"
            type="primary"
            plain
            @click="emit('editStaticOptions', row)"
          >
            已配 {{ parseStaticOptions(row.staticOptions).length }} 项
          </el-button>
          <el-button v-else link type="primary" @click="emit('editStaticOptions', row)">配置选项</el-button>
        </template>
      </el-table-column>
      <el-table-column label="显示" width="56" align="center">
        <template #default="{ row }">
          <el-checkbox v-model="row.visible" />
        </template>
      </el-table-column>
      <el-table-column label="排序" width="56" align="center">
        <template #default="{ row }">
          <el-checkbox v-model="row.sortable" />
        </template>
      </el-table-column>
      <el-table-column label="导出" width="56" align="center">
        <template #default="{ row }">
          <el-checkbox v-model="row.exportable" />
        </template>
      </el-table-column>
      <el-table-column label="表尾汇总" width="118">
        <template #default="{ row }">
          <el-select v-model="row.summaryType" clearable placeholder="不汇总" style="width: 100%">
            <el-option label="求和 (SUM)" value="SUM" />
            <el-option label="均值 (AVG)" value="AVG" />
            <el-option label="计数 (COUNT)" value="COUNT" />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="132" fixed="right" align="center">
        <template #default="{ $index }">
          <div class="row-op-group">
            <el-tooltip content="上移" placement="top">
              <el-button
                link
                type="primary"
                icon="ArrowUp"
                :disabled="$index === 0"
                @click="moveItem(columns, $index, -1)"
              />
            </el-tooltip>
            <el-tooltip content="下移" placement="top">
              <el-button
                link
                type="primary"
                icon="ArrowDown"
                :disabled="$index === columns.length - 1"
                @click="moveItem(columns, $index, 1)"
              />
            </el-tooltip>
            <el-button link type="danger" @click="columns.splice($index, 1)">删除</el-button>
          </div>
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
.row-op-group {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 4px;
  white-space: nowrap;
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
