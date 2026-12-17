<script setup lang="ts">
import type { LstabActionConfig } from '@/api/cmpt'

defineProps<{
  actions: LstabActionConfig[]
}>()

const emit = defineEmits<{
  addAction: []
  applyCrudPreset: []
}>()
</script>

<template>
  <div class="sub-toolbar">
    <span class="sub-tip">
      内置「打开详情/新增/编辑/删除」零代码闭环，也支持事件派发、路由跳转与外部接口调用（支持 ${id} 占位符）。
    </span>
    <div class="sub-actions">
      <el-button type="primary" plain @click="emit('applyCrudPreset')">一键补齐增改删查</el-button>
      <el-button type="primary" @click="emit('addAction')">+ 新增按钮</el-button>
    </div>
  </div>

  <div class="designer-table-card">
    <el-table :data="actions" stripe style="width: 100%">
      <el-table-column label="按钮编码" width="125">
        <template #default="{ row }">
          <el-input v-model="row.actionCode" placeholder="view / add" />
        </template>
      </el-table-column>
      <el-table-column label="按钮名称" width="125">
        <template #default="{ row }">
          <el-input v-model="row.actionName" placeholder="查看详情" />
        </template>
      </el-table-column>
      <el-table-column label="展示位置" width="130">
        <template #default="{ row }">
          <el-select v-model="row.position" style="width: 100%">
            <el-option label="顶部工具栏" value="TOOLBAR" />
            <el-option label="行内操作列" value="ROW" />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column label="样式" width="115">
        <template #default="{ row }">
          <el-select v-model="row.btnType" style="width: 100%">
            <el-option label="主色" value="primary" />
            <el-option label="默认" value="default" />
            <el-option label="成功" value="success" />
            <el-option label="警告" value="warning" />
            <el-option label="危险" value="danger" />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column label="响应动作" width="150">
        <template #default="{ row }">
          <el-select v-model="row.actionType" style="width: 100%">
            <el-option label="打开详情抽屉" value="OPEN_DETAIL" />
            <el-option label="打开新增抽屉" value="OPEN_CREATE" />
            <el-option label="打开编辑抽屉" value="OPEN_EDIT" />
            <el-option label="单表删除记录" value="DELETE_ROW" />
            <el-option label="派发事件" value="EMIT" />
            <el-option label="路由跳转" value="ROUTE" />
            <el-option label="打开外链" value="URL" />
            <el-option label="调用删除接口" value="DELETE_API" />
            <el-option label="调用提交接口" value="API_POST" />
            <el-option label="导出数据" value="EXPORT" />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column label="目标地址 / 接口" min-width="175">
        <template #default="{ row }">
          <el-input v-model="row.actionTarget" placeholder="如 /sys/user/${id}" />
        </template>
      </el-table-column>
      <el-table-column label="权限标识" width="145">
        <template #default="{ row }">
          <el-input v-model="row.permCode" placeholder="留空不鉴权" />
        </template>
      </el-table-column>
      <el-table-column label="确认提示" width="150">
        <template #default="{ row }">
          <el-input v-model="row.confirmText" placeholder="可选二次确认文案" />
        </template>
      </el-table-column>
      <el-table-column label="操作" width="80" fixed="right" align="center">
        <template #default="{ $index }">
          <el-button link type="danger" @click="actions.splice($index, 1)">删除</el-button>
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
</style>
