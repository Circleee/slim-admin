<script setup lang="ts">
import type { LstabFieldConfig } from '@/api/cmpt'

defineProps<{
  columns: LstabFieldConfig[]
  allowWrite: boolean
  isTableResource: boolean
}>()

const emit = defineEmits<{
  applyCrudPreset: []
}>()

const FORM_CONTROLS = [
  { label: '单行文本', value: 'INPUT' },
  { label: '多行文本', value: 'TEXTAREA' },
  { label: '数字输入', value: 'NUMBER' },
  { label: '布尔开关', value: 'SWITCH' },
  { label: '数据字典', value: 'DICT_SELECT' },
  { label: '静态下拉', value: 'SELECT' },
  { label: '组织机构', value: 'ORG_SELECT' },
  { label: '日期选择', value: 'DATE' },
  { label: '日期时间', value: 'DATETIME' },
  { label: '附件上传', value: 'UPLOAD' }
]
</script>

<template>
  <div class="sub-toolbar">
    <span class="sub-tip">
      复用展示列元数据生成「详情抽屉」与「单表新增/编辑抽屉」。
      <template v-if="!isTableResource">当前绑定 SQL/视图资源，仅支持详情抽屉（写入已禁用）。</template>
      <template v-else-if="!allowWrite">
        如需运行时增删改，请在「基本参数」开启「允许单表增删改」或点击右侧快捷配置。
      </template>
      <template v-else>未勾选「表单可填」的列在提交时将被后端自动过滤，确保敏感列安全。</template>
    </span>
    <el-button v-if="isTableResource" type="primary" plain @click="emit('applyCrudPreset')">
      一键补齐增改删查按钮
    </el-button>
  </div>

  <div class="designer-table-card">
    <el-table :data="columns" stripe style="width: 100%">
      <el-table-column label="字段" width="165">
        <template #default="{ row }">
          <div class="field-cell">
            <strong>{{ row.label || row.fieldName }}</strong>
            <span class="field-code">{{ row.fieldName }}</span>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="详情展示" width="84" align="center">
        <template #default="{ row }">
          <el-checkbox v-model="row.detailVisible" />
        </template>
      </el-table-column>
      <el-table-column label="表单可填" width="84" align="center">
        <template #default="{ row }">
          <el-checkbox v-model="row.formVisible" :disabled="!isTableResource" />
        </template>
      </el-table-column>
      <el-table-column label="必填" width="66" align="center">
        <template #default="{ row }">
          <el-checkbox v-model="row.formRequired" :disabled="!isTableResource || !row.formVisible" />
        </template>
      </el-table-column>
      <el-table-column label="编辑只读" width="84" align="center">
        <template #default="{ row }">
          <el-checkbox v-model="row.formReadonly" :disabled="!isTableResource || !row.formVisible" />
        </template>
      </el-table-column>
      <el-table-column label="表单控件" width="142">
        <template #default="{ row }">
          <el-select
            v-model="row.formControlType"
            :disabled="!isTableResource || !row.formVisible"
            style="width: 100%"
          >
            <el-option v-for="c in FORM_CONTROLS" :key="c.value" :label="c.label" :value="c.value" />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column label="默认值" width="130">
        <template #default="{ row }">
          <el-input
            v-model="row.defaultValue"
            :disabled="!isTableResource || !row.formVisible"
            placeholder="新增默认值"
          />
        </template>
      </el-table-column>
      <el-table-column label="输入提示" min-width="150">
        <template #default="{ row }">
          <el-input
            v-model="row.placeholder"
            :disabled="!isTableResource || !row.formVisible"
            placeholder="例如：请输入..."
          />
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
.field-cell {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.field-code {
  font-size: 12px;
  color: var(--slim-text-muted);
  font-family: Consolas, monospace;
}
</style>
