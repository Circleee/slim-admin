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
  <div v-if="!shouldHide" class="fa-pagination-wrap">
    <div class="fa-pagination-summary">
      <span>
        共
        <strong class="fa-mono">{{ total }}</strong>
        条
      </span>
      <span class="summary-sep">/</span>
      <span class="summary-pages fa-mono">第 {{ pageNum }} / {{ totalPages }} 页</span>
    </div>

    <el-config-provider :locale="elLocale">
      <el-pagination
        class="fa-pagination"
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
.fa-pagination-wrap {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px;
}

.fa-pagination-summary {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  color: var(--fa-text-secondary);
}

.fa-pagination-summary strong {
  color: var(--fa-text-primary);
  font-weight: 600;
}

.summary-sep {
  color: var(--fa-border-strong);
}

.summary-pages {
  color: var(--fa-text-muted);
}

.fa-pagination {
  --el-pagination-button-height: 30px;
  --el-pagination-button-width: 30px;
  --el-pagination-font-size: 13px;
  --el-pagination-border-radius: var(--fa-radius, 8px);
  display: flex;
  align-items: center;
  gap: 6px;
}

.fa-pagination :deep(.btn-prev),
.fa-pagination :deep(.btn-next),
.fa-pagination :deep(.el-pager li) {
  min-width: 30px;
  height: 30px;
  line-height: 28px;
  margin: 0 2px;
  border-radius: var(--fa-radius, 8px) !important;
  border: 1px solid var(--fa-border);
  background-color: var(--fa-bg-surface) !important;
  color: var(--fa-text-secondary);
  font-weight: 500;
  font-variant-numeric: tabular-nums;
  transition:
    border-color 0.15s ease,
    color 0.15s ease,
    background-color 0.15s ease,
    box-shadow 0.15s ease;
}

.fa-pagination :deep(.btn-prev:hover:not(:disabled)),
.fa-pagination :deep(.btn-next:hover:not(:disabled)),
.fa-pagination :deep(.el-pager li:hover:not(.is-active)) {
  border-color: var(--fa-primary);
  color: var(--fa-primary);
  background-color: var(--fa-primary-soft) !important;
}

.fa-pagination :deep(.el-pager li.is-active) {
  border-color: var(--fa-primary);
  background-color: var(--fa-primary) !important;
  color: #ffffff !important;
  font-weight: 600;
  box-shadow: 0 2px 6px color-mix(in srgb, var(--fa-primary) 28%, transparent);
}

.fa-pagination :deep(.btn-prev:disabled),
.fa-pagination :deep(.btn-next:disabled) {
  background-color: var(--fa-bg-subtle) !important;
  border-color: var(--fa-border);
  color: var(--fa-text-muted);
  opacity: 0.55;
}

.fa-pagination :deep(.el-pagination__sizes) {
  margin-right: 6px;
}

.fa-pagination :deep(.el-pagination__sizes .el-select) {
  width: 104px;
}

.fa-pagination :deep(.el-pagination__sizes .el-select__wrapper) {
  min-height: 30px;
  height: 30px;
  padding: 0 10px;
  font-size: 13px;
  box-shadow: 0 0 0 1px var(--fa-border) inset;
  background-color: var(--fa-bg-surface);
}

.fa-pagination :deep(.el-pagination__jump) {
  margin-left: 8px;
  font-size: 13px;
  color: var(--fa-text-secondary);
}

.fa-pagination :deep(.el-pagination__editor.el-input) {
  width: 52px;
  margin: 0 6px;
}

.fa-pagination :deep(.el-pagination__editor .el-input__wrapper) {
  height: 30px;
  padding: 0 8px;
  box-shadow: 0 0 0 1px var(--fa-border) inset;
}

@media (max-width: 720px) {
  .fa-pagination-wrap {
    justify-content: center;
  }
}
</style>
