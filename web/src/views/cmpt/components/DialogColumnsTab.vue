<script setup lang="ts">
import type { DialogColumnItem, ResourceFieldRecord } from '@/api/cmpt'
import type { DictTypeRecord } from '@/api/system'
import { applyColumnFieldPick } from './dialogDesignerUtils'

const props = defineProps<{
  columns: DialogColumnItem[]
  resFields: ResourceFieldRecord[]
  dictOptions: DictTypeRecord[]
}>()

const emit = defineEmits<{
  importColumns: []
  addColumn: []
  moveColumn: [index: number, delta: -1 | 1]
  removeColumn: [index: number]
}>()

function onColFieldPick(col: DialogColumnItem) {
  applyColumnFieldPick(col, props.resFields)
}
</script>

<template>
  <div class="tab-pane">
    <div class="pane-toolbar">
      <span class="pane-tip">配置弹窗内数据表格展示的列，可绑定字典自动翻译为标签。</span>
      <div class="pane-actions">
        <el-button @click="emit('importColumns')">从资源导入常用列</el-button>
        <el-button type="primary" @click="emit('addColumn')">+ 新增展示列</el-button>
      </div>
    </div>
    <el-table :data="columns" border stripe style="width: 100%">
      <el-table-column label="字段名" width="180">
        <template #default="{ row }">
          <el-select
            v-model="row.fieldName"
            filterable
            allow-create
            placeholder="选择字段"
            style="width: 100%"
            @change="onColFieldPick(row)"
          >
            <el-option v-for="f in resFields" :key="f.fieldName" :label="f.fieldName" :value="f.fieldName" />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column label="列标题" width="150">
        <template #default="{ row }">
          <el-input v-model="row.label" placeholder="列标题" />
        </template>
      </el-table-column>
      <el-table-column label="固定宽" width="105">
        <template #default="{ row }">
          <el-input v-model="row.width" placeholder="如 120" />
        </template>
      </el-table-column>
      <el-table-column label="最小宽" width="105">
        <template #default="{ row }">
          <el-input v-model="row.minWidth" placeholder="如 150" />
        </template>
      </el-table-column>
      <el-table-column label="绑定字典（可选）" min-width="170">
        <template #default="{ row }">
          <el-select v-model="row.dictType" clearable filterable placeholder="不绑定" style="width: 100%">
            <el-option
              v-for="d in dictOptions"
              :key="d.dictType"
              :label="`${d.dictName} (${d.dictType})`"
              :value="d.dictType"
            />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="135" fixed="right">
        <template #default="{ $index }">
          <el-button link type="primary" :disabled="$index === 0" @click="emit('moveColumn', $index, -1)">
            上移
          </el-button>
          <el-button
            link
            type="primary"
            :disabled="$index === columns.length - 1"
            @click="emit('moveColumn', $index, 1)"
          >
            下移
          </el-button>
          <el-button link type="danger" @click="emit('removeColumn', $index)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
  </div>
</template>

<style lang="scss" scoped>
@use './dialogDesignerPane' as *;

.pane-actions {
  display: flex;
  gap: 8px;
}
</style>
