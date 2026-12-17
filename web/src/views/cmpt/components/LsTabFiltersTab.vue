<script setup lang="ts">
import type { LstabFilterConfig } from '@/api/cmpt'
import { formatOpSymbol, parseFilterConditions } from './lstabDesignerUtils'

defineProps<{
  filters: LstabFilterConfig[]
}>()

const emit = defineEmits<{
  addFilter: []
  editConditions: [row: LstabFilterConfig]
}>()
</script>

<template>
  <div class="sub-toolbar">
    <span class="sub-tip">
      在表头展示一键切换的快捷筛选胶囊，可可视化组合多个字段条件（不设条件即表示「全部」）。
    </span>
    <el-button type="primary" @click="emit('addFilter')">+ 新增筛选项</el-button>
  </div>

  <div class="designer-table-card">
    <el-table :data="filters" stripe style="width: 100%">
      <el-table-column label="所属分组" width="160">
        <template #default="{ row }">
          <el-input v-model="row.groupName" placeholder="如：账号状态" />
        </template>
      </el-table-column>
      <el-table-column label="选项名称" width="145">
        <template #default="{ row }">
          <el-input v-model="row.label" placeholder="如：全部 / 正常" />
        </template>
      </el-table-column>
      <el-table-column label="过滤条件" min-width="300">
        <template #default="{ row }">
          <div class="cond-summary-cell">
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
            <el-tag v-else type="info" effect="light">全部数据（无附加条件）</el-tag>
            <el-button link type="primary" @click="emit('editConditions', row)">配置条件</el-button>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="默认选中" width="90" align="center">
        <template #default="{ row }">
          <el-checkbox v-model="row.isDefault" />
        </template>
      </el-table-column>
      <el-table-column label="停用" width="75" align="center">
        <template #default="{ row }">
          <el-checkbox v-model="row.disabled" />
        </template>
      </el-table-column>
      <el-table-column label="操作" width="80" fixed="right" align="center">
        <template #default="{ $index }">
          <el-button link type="danger" @click="filters.splice($index, 1)">删除</el-button>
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
.cond-summary-cell {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
}
</style>
