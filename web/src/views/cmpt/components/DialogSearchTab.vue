<script setup lang="ts">
import type { DialogSearchItem, ResourceFieldRecord } from '@/api/cmpt'
import type { DictTypeRecord } from '@/api/system'
import { applySearchFieldPick } from './dialogDesignerUtils'

const props = defineProps<{
  searchFields: DialogSearchItem[]
  resFields: ResourceFieldRecord[]
  dictOptions: DictTypeRecord[]
}>()

const emit = defineEmits<{
  addSearchField: []
  removeSearchField: [index: number]
}>()

function onSearchFieldPick(sf: DialogSearchItem) {
  applySearchFieldPick(sf, props.resFields)
}
</script>

<template>
  <div class="tab-pane">
    <div class="pane-toolbar">
      <span class="pane-tip">配置弹窗顶部的快捷筛选条件，支持模糊搜索与字典下拉。</span>
      <el-button type="primary" @click="emit('addSearchField')">+ 新增查询条件</el-button>
    </div>
    <el-table :data="searchFields" border stripe style="width: 100%">
      <el-table-column label="字段名" width="165">
        <template #default="{ row }">
          <el-select
            v-model="row.fieldName"
            filterable
            allow-create
            placeholder="选择字段"
            style="width: 100%"
            @change="onSearchFieldPick(row)"
          >
            <el-option v-for="f in resFields" :key="f.fieldName" :label="f.fieldName" :value="f.fieldName" />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column label="标签" width="130">
        <template #default="{ row }">
          <el-input v-model="row.label" placeholder="如：姓名" />
        </template>
      </el-table-column>
      <el-table-column label="匹配方式" width="110">
        <template #default="{ row }">
          <el-select v-model="row.queryOp" style="width: 100%">
            <el-option label="模糊" value="LIKE" />
            <el-option label="精确" value="EQ" />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column label="控件类型" width="130">
        <template #default="{ row }">
          <el-select v-model="row.controlType" style="width: 100%">
            <el-option label="文本框" value="INPUT" />
            <el-option label="字典下拉" value="DICT_SELECT" />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column label="字典类型" min-width="160">
        <template #default="{ row }">
          <el-select
            v-model="row.dictType"
            clearable
            filterable
            :disabled="row.controlType !== 'DICT_SELECT'"
            placeholder="仅字典下拉可用"
            style="width: 100%"
          >
            <el-option v-for="d in dictOptions" :key="d.dictType" :label="d.dictName" :value="d.dictType" />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column label="占位提示" min-width="140">
        <template #default="{ row }">
          <el-input v-model="row.placeholder" placeholder="占位文字" />
        </template>
      </el-table-column>
      <el-table-column label="操作" width="76" fixed="right">
        <template #default="{ $index }">
          <el-button link type="danger" @click="emit('removeSearchField', $index)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
  </div>
</template>

<style lang="scss" scoped>
@use './dialogDesignerPane' as *;
</style>
