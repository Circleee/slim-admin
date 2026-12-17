<script setup lang="ts">
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import en from 'element-plus/es/locale/lang/en'

const props = withDefaults(
  defineProps<{
    /** 当前页码（支持 v-model:page-num） */
    pageNum: number
    /** 每页条数（支持 v-model:page-size） */
    pageSize: number
    /** 数据总条数 */
    total: number
    /** 每页条数可选项 */
    pageSizes?: number[]
    /** 是否显示快速跳转页码输入框 */
    showJumper?: boolean
    /** 只有一页时是否隐藏 */
    hideOnSinglePage?: boolean
  }>(),
  {
    pageSizes: () => [10, 20, 50, 100],
    showJumper: true,
    hideOnSinglePage: false
  }
)

const emit = defineEmits<{
  (e: 'update:pageNum', val: number): void
  (e: 'update:pageSize', val: number): void
  (e: 'change', payload: { pageNum: number; pageSize: number }): void
}>()

const { locale } = useI18n()
const elLocale = computed(() => (locale.value === 'en-US' ? en : zhCn))

const totalPages = computed(() => {
  if (!props.total || props.total <= 0) return 1
  return Math.max(1, Math.ceil(props.total / Math.max(1, props.pageSize)))
})

const shouldHide = computed(() => props.hideOnSinglePage && totalPages.value <= 1)

const layout = computed(() =>
  props.showJumper ? 'sizes, prev, pager, next, jumper' : 'sizes, prev, pager, next'
)

function handleCurrentChange(val: number) {
  emit('update:pageNum', val)
  emit('change', { pageNum: val, pageSize: props.pageSize })
}

function handleSizeChange(val: number) {
  emit('update:pageSize', val)
  emit('update:pageNum', 1)
  emit('change', { pageNum: 1, pageSize: val })
}
</script>

<template>
  <div v-if="!shouldHide" class="slim-pagination-wrap">
    <div class="slim-pagination-summary">
      <span>
        共
        <strong class="slim-mono">{{ total }}</strong>
        条
      </span>
      <span class="summary-sep">/</span>
      <span class="summary-pages slim-mono">第 {{ pageNum }} / {{ totalPages }} 页</span>
    </div>

    <el-config-provider :locale="elLocale">
      <el-pagination
        class="slim-pagination"
        background
        :current-page="pageNum"
        :page-size="pageSize"
        :page-sizes="pageSizes"
        :total="total"
        :layout="layout"
        @current-change="handleCurrentChange"
        @size-change="handleSizeChange"
      />
    </el-config-provider>
  </div>
</template>

<style lang="scss" scoped>
.slim-pagination-wrap {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px;
}

.slim-pagination-summary {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  color: var(--slim-text-secondary);
}

.slim-pagination-summary strong {
  color: var(--slim-text-primary);
  font-weight: 600;
}

.summary-sep {
  color: var(--slim-border-strong);
}

.summary-pages {
  color: var(--slim-text-muted);
}

.slim-pagination {
  --el-pagination-button-height: 30px;
  --el-pagination-button-width: 30px;
  --el-pagination-font-size: 13px;
  --el-pagination-border-radius: var(--slim-radius, 8px);
  display: flex;
  align-items: center;
  gap: 6px;
}

.slim-pagination :deep(.btn-prev),
.slim-pagination :deep(.btn-next),
.slim-pagination :deep(.el-pager li) {
  min-width: 30px;
  height: 30px;
  line-height: 28px;
  margin: 0 2px;
  border-radius: var(--slim-radius, 8px) !important;
  border: 1px solid var(--slim-border);
  background-color: var(--slim-bg-surface) !important;
  color: var(--slim-text-secondary);
  font-weight: 500;
  font-variant-numeric: tabular-nums;
  transition:
    border-color 0.15s ease,
    color 0.15s ease,
    background-color 0.15s ease,
    box-shadow 0.15s ease;
}

.slim-pagination :deep(.btn-prev:hover:not(:disabled)),
.slim-pagination :deep(.btn-next:hover:not(:disabled)),
.slim-pagination :deep(.el-pager li:hover:not(.is-active)) {
  border-color: var(--slim-primary);
  color: var(--slim-primary);
  background-color: var(--slim-primary-soft) !important;
}

.slim-pagination :deep(.el-pager li.is-active) {
  border-color: var(--slim-primary);
  background-color: var(--slim-primary) !important;
  color: #ffffff !important;
  font-weight: 600;
  box-shadow: 0 2px 6px color-mix(in srgb, var(--slim-primary) 28%, transparent);
}

.slim-pagination :deep(.btn-prev:disabled),
.slim-pagination :deep(.btn-next:disabled) {
  background-color: var(--slim-bg-subtle) !important;
  border-color: var(--slim-border);
  color: var(--slim-text-muted);
  opacity: 0.55;
}

.slim-pagination :deep(.el-pagination__sizes) {
  margin-right: 6px;
}

.slim-pagination :deep(.el-pagination__sizes .el-select) {
  width: 104px;
}

.slim-pagination :deep(.el-pagination__sizes .el-select__wrapper) {
  min-height: 30px;
  height: 30px;
  padding: 0 10px;
  font-size: 13px;
  box-shadow: 0 0 0 1px var(--slim-border) inset;
  background-color: var(--slim-bg-surface);
}

.slim-pagination :deep(.el-pagination__jump) {
  margin-left: 8px;
  font-size: 13px;
  color: var(--slim-text-secondary);
}

.slim-pagination :deep(.el-pagination__editor.el-input) {
  width: 52px;
  margin: 0 6px;
}

.slim-pagination :deep(.el-pagination__editor .el-input__wrapper) {
  height: 30px;
  padding: 0 8px;
  box-shadow: 0 0 0 1px var(--slim-border) inset;
}

@media (max-width: 720px) {
  .slim-pagination-wrap {
    justify-content: center;
  }
}
</style>
