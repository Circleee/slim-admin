<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { ElMessage, type TableInstance } from 'element-plus'
import { CircleClose, Search } from '@element-plus/icons-vue'
import {
  fetchDialogRuntimeConfig,
  queryDialogRuntimeData,
  resolveDialogLabelsApi,
  type DialogFullConfig
} from '@/api/cmpt'
import FaDictSelect from '@/components/common/FaDictSelect.vue'
import FaPagination from '@/components/common/FaPagination.vue'

export interface DialogConfirmPayload {
  values: string[]
  labels: string[]
  rows: Record<string, unknown>[]
}

const props = withDefaults(
  defineProps<{
    modelValue?: string | string[] | null
    code: string
    multiple?: boolean
    placeholder?: string
    disabled?: boolean
    clearable?: boolean
    extraParams?: Record<string, unknown>
    triggerMode?: 'input' | 'button'
    buttonText?: string
  }>(),
  {
    modelValue: '',
    multiple: undefined,
    placeholder: '点击选择...',
    disabled: false,
    clearable: true,
    extraParams: () => ({}),
    triggerMode: 'input',
    buttonText: '选择数据'
  }
)

const emit = defineEmits<{
  (e: 'update:modelValue', value: string | string[]): void
  (e: 'confirm', payload: DialogConfirmPayload): void
  (e: 'clear'): void
}>()

const visible = ref(false)
const configLoading = ref(false)
const dataLoading = ref(false)
const config = ref<DialogFullConfig | null>(null)
const labelCache = ref<Record<string, string>>({})

const queryParams = ref<Record<string, unknown>>({})
const rows = ref<Record<string, unknown>[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)

const tableRef = ref<TableInstance>()
const syncingSelection = ref(false)

const pendingMap = ref<Map<string, Record<string, unknown>>>(new Map())
const pendingSingleKey = ref('')

const isMultiple = computed(() => {
  if (typeof props.multiple === 'boolean') return props.multiple
  if (config.value) return config.value.selectionMode === 'MULTIPLE'
  return Array.isArray(props.modelValue)
})

const selectedValues = computed<string[]>(() => {
  const val = props.modelValue
  if (!val) return []
  if (Array.isArray(val)) return val.map((v) => String(v)).filter((v) => v.length > 0)
  return String(val).trim() ? [String(val).trim()] : []
})

const selectedDisplayItems = computed(() =>
  selectedValues.value.map((v) => ({
    value: v,
    label: labelCache.value[v] || v
  }))
)

const pendingList = computed(() =>
  Array.from(pendingMap.value.entries()).map(([val, row]) => ({
    value: val,
    label: getRowLabel(row, val),
    row
  }))
)

function getRowValue(row: Record<string, unknown>): string {
  const field = config.value?.valueField || 'id'
  const v = row[field]
  return v === null || v === undefined ? '' : String(v)
}

function getRowLabel(row: Record<string, unknown>, fallbackVal = ''): string {
  const field = config.value?.labelField || 'name'
  const v = row[field]
  if (v !== null && v !== undefined && String(v).trim() !== '') {
    return String(v)
  }
  return labelCache.value[fallbackVal] || fallbackVal
}

function rowClassName({ row }: { row: Record<string, unknown> }) {
  const key = getRowValue(row)
  return key && pendingMap.value.has(key) ? 'fa-picker-row-selected' : ''
}

async function hydrateLabels(vals: string[]) {
  if (!props.code || !vals.length) return
  const missing = vals.filter((v) => !labelCache.value[v])
  if (!missing.length) return
  try {
    const resolved = await resolveDialogLabelsApi(props.code, missing)
    labelCache.value = { ...labelCache.value, ...resolved }
  } catch {
    // 忽略回显异常
  }
}

watch(
  () => [props.code, selectedValues.value.join(',')],
  () => {
    hydrateLabels(selectedValues.value)
  },
  { immediate: true }
)

async function open() {
  if (props.disabled) return
  visible.value = true
  try {
    if (!config.value || config.value.dialogCode !== props.code) {
      configLoading.value = true
      config.value = await fetchDialogRuntimeConfig(props.code)
      pageSize.value = config.value.pageSize || 10
    }
    const initQuery: Record<string, unknown> = {}
    for (const sf of config.value.searchFields || []) {
      initQuery[sf.fieldName] = ''
    }
    queryParams.value = initQuery
    pageNum.value = 1

    const map = new Map<string, Record<string, unknown>>()
    for (const v of selectedValues.value) {
      map.set(v, {
        [config.value.valueField]: v,
        [config.value.labelField]: labelCache.value[v] || v
      })
    }
    pendingMap.value = map
    pendingSingleKey.value = selectedValues.value[0] || ''

    await loadData()
  } catch (err: any) {
    if (err?.message) ElMessage.error(err.message)
    else if (err?.code !== 401) ElMessage.error('加载选择弹窗配置失败')
    visible.value = false
  } finally {
    configLoading.value = false
  }
}

async function loadData() {
  if (!config.value) return
  dataLoading.value = true
  try {
    const res = await queryDialogRuntimeData({
      dialogCode: config.value.dialogCode,
      pageNum: pageNum.value,
      pageSize: pageSize.value,
      queryParams: queryParams.value,
      extraParams: props.extraParams
    })
    rows.value = res.records || []
    total.value = res.total || 0
    for (const row of rows.value) {
      const k = getRowValue(row)
      if (k && pendingMap.value.has(k)) {
        pendingMap.value.set(k, row)
      }
    }
    if (isMultiple.value) {
      await syncTableCheckbox()
    }
  } catch (err: any) {
    if (err?.message) ElMessage.error(err.message)
    else if (err?.code !== 401) ElMessage.error('查询选择数据失败')
  } finally {
    dataLoading.value = false
  }
}

async function syncTableCheckbox() {
  await nextTick()
  if (!tableRef.value) return
  syncingSelection.value = true
  tableRef.value.clearSelection()
  for (const row of rows.value) {
    if (pendingMap.value.has(getRowValue(row))) {
      tableRef.value.toggleRowSelection(row, true)
    }
  }
  syncingSelection.value = false
}

function handleSearch() {
  pageNum.value = 1
  loadData()
}

function resetSearch() {
  if (!config.value) return
  const initQuery: Record<string, unknown> = {}
  for (const sf of config.value.searchFields || []) {
    initQuery[sf.fieldName] = ''
  }
  queryParams.value = initQuery
  pageNum.value = 1
  loadData()
}

function onRowClick(row: Record<string, unknown>) {
  const key = getRowValue(row)
  if (!key) return
  if (isMultiple.value) {
    const next = new Map(pendingMap.value)
    if (next.has(key)) {
      next.delete(key)
    } else {
      next.set(key, row)
    }
    pendingMap.value = next
    syncTableCheckbox()
  } else {
    pendingSingleKey.value = key
    const next = new Map<string, Record<string, unknown>>()
    next.set(key, row)
    pendingMap.value = next
  }
}

function onRowDblClick(row: Record<string, unknown>) {
  if (!isMultiple.value) {
    onRowClick(row)
    confirmSelection()
  }
}

function onTableSelectionChange(selectedRows: Record<string, unknown>[]) {
  if (syncingSelection.value || !isMultiple.value) return
  const currentPageKeys = new Set(rows.value.map((r) => getRowValue(r)))
  const next = new Map(pendingMap.value)
  for (const key of currentPageKeys) {
    next.delete(key)
  }
  for (const row of selectedRows) {
    const k = getRowValue(row)
    if (k) next.set(k, row)
  }
  pendingMap.value = next
}

function removePending(val: string) {
  const next = new Map(pendingMap.value)
  next.delete(val)
  pendingMap.value = next
  if (pendingSingleKey.value === val) {
    pendingSingleKey.value = ''
  }
  if (isMultiple.value) {
    syncTableCheckbox()
  }
}

function clearPending() {
  pendingMap.value = new Map()
  pendingSingleKey.value = ''
  if (isMultiple.value) {
    syncTableCheckbox()
  }
}

function confirmSelection() {
  const items = pendingList.value
  const values = items.map((it) => it.value)
  const labels = items.map((it) => it.label)
  const selectedRows = items.map((it) => it.row)

  const nextCache = { ...labelCache.value }
  items.forEach((it) => {
    nextCache[it.value] = it.label
  })
  labelCache.value = nextCache

  const modelOut: string | string[] = isMultiple.value ? values : values[0] || ''
  emit('update:modelValue', modelOut)
  emit('confirm', { values, labels, rows: selectedRows })
  visible.value = false
}

function handleClearAll(e: Event) {
  e.stopPropagation()
  if (props.disabled) return
  emit('update:modelValue', isMultiple.value ? [] : '')
  emit('clear')
}

function removeSelectedTag(val: string) {
  if (props.disabled) return
  const nextVals = selectedValues.value.filter((v) => v !== val)
  emit('update:modelValue', isMultiple.value ? nextVals : '')
}

defineExpose({ open })
</script>

<template>
  <div class="fa-picker-host">
    <!-- 按钮触发模式 -->
    <template v-if="triggerMode === 'button'">
      <el-button type="primary" plain :icon="Search" :disabled="disabled" @click="open">
        {{ buttonText }}
      </el-button>
    </template>

    <!-- 输入框触发模式 -->
    <div
      v-else
      class="fa-picker-trigger"
      :class="{ 'is-disabled': disabled, 'has-value': selectedDisplayItems.length > 0 }"
      @click="open"
    >
      <div class="fa-picker-content">
        <template v-if="selectedDisplayItems.length">
          <template v-if="isMultiple">
            <el-tag
              v-for="item in selectedDisplayItems"
              :key="item.value"
              type="primary"
              effect="light"
              :closable="!disabled"
              @close="removeSelectedTag(item.value)"
              @click.stop
            >
              {{ item.label }}
            </el-tag>
          </template>
          <span v-else class="fa-picker-single-text">{{ selectedDisplayItems[0].label }}</span>
        </template>
        <span v-else class="fa-picker-placeholder">{{ placeholder }}</span>
      </div>
      <div class="fa-picker-suffix">
        <el-icon
          v-if="clearable && !disabled && selectedDisplayItems.length"
          class="fa-picker-clear"
          @click="handleClearAll"
        >
          <CircleClose />
        </el-icon>
        <el-icon class="fa-picker-search-icon"><Search /></el-icon>
      </div>
    </div>

    <!-- 动态数据选择弹窗 -->
    <el-dialog
      v-model="visible"
      :width="config?.dialogWidth || '860px'"
      append-to-body
      destroy-on-close
      class="fa-picker-dialog"
    >
      <template #header>
        <div class="fa-picker-header">
          <span class="fa-picker-bar" />
          <span class="fa-picker-title">{{ config?.dialogName || '选择数据' }}</span>
          <el-tag :type="isMultiple ? 'primary' : 'success'" effect="light">
            {{ isMultiple ? '多选' : '单选' }}
          </el-tag>
        </div>
      </template>

      <div v-loading="configLoading" class="fa-picker-body">
        <!-- 筛选条 -->
        <div v-if="config?.searchFields?.length" class="fa-picker-search-card">
          <div class="fa-picker-search-inputs">
            <template v-for="sf in config.searchFields" :key="sf.fieldName">
              <FaDictSelect
                v-if="sf.controlType === 'DICT_SELECT' && sf.dictType"
                v-model="queryParams[sf.fieldName] as string"
                :dict-type="sf.dictType"
                :placeholder="sf.placeholder || sf.label"
                width="175px"
                @change="handleSearch"
              />
              <el-input
                v-else
                v-model="queryParams[sf.fieldName] as string"
                :placeholder="sf.placeholder || `请输入${sf.label}`"
                clearable
                style="width: 190px"
                @keyup.enter="handleSearch"
              />
            </template>
          </div>
          <div class="fa-picker-search-actions">
            <el-button type="primary" @click="handleSearch">查询</el-button>
            <el-button @click="resetSearch">重置</el-button>
          </div>
        </div>

        <!-- 多选模式：已选托盘 -->
        <div v-if="isMultiple && pendingList.length" class="fa-picker-selected-bar">
          <span class="fa-selected-label">已选 {{ pendingList.length }} 项</span>
          <div class="fa-selected-tags">
            <el-tag
              v-for="item in pendingList"
              :key="item.value"
              type="primary"
              closable
              effect="light"
              @close="removePending(item.value)"
            >
              {{ item.label }}
            </el-tag>
          </div>
          <el-button link type="danger" @click="clearPending">清空</el-button>
        </div>

        <!-- 表格 + 分页一体化卡片 -->
        <div class="fa-picker-table-card">
          <el-table
            ref="tableRef"
            v-loading="dataLoading"
            :data="rows"
            stripe
            height="360px"
            style="width: 100%"
            :row-class-name="rowClassName"
            @row-click="onRowClick"
            @row-dblclick="onRowDblClick"
            @selection-change="onTableSelectionChange"
          >
            <el-table-column v-if="isMultiple" type="selection" width="48" align="center" />
            <el-table-column v-else width="50" align="center" label="">
              <template #default="{ row }">
                <el-radio
                  class="fa-picker-radio"
                  :model-value="pendingSingleKey"
                  :value="getRowValue(row)"
                  @change="onRowClick(row)"
                />
              </template>
            </el-table-column>

            <el-table-column
              v-for="col in config?.displayColumns || []"
              :key="col.fieldName"
              :prop="col.fieldName"
              :label="col.label"
              :width="col.width || undefined"
              :min-width="col.minWidth || undefined"
              show-overflow-tooltip
            >
              <template #default="{ row }">
                <el-tag
                  v-if="col.dictType && row[col.fieldName + '__label']"
                  :type="(row[col.fieldName + '__tagType'] || 'info') as any"
                  effect="light"
                >
                  {{ row[col.fieldName + '__label'] }}
                </el-tag>
                <span v-else>{{ row[col.fieldName] ?? '-' }}</span>
              </template>
            </el-table-column>
          </el-table>

          <div class="fa-picker-pager-bar">
            <FaPagination
              v-model:page-num="pageNum"
              v-model:page-size="pageSize"
              :total="total"
              :page-sizes="[10, 20, 50]"
              @change="loadData"
            />
          </div>
        </div>
      </div>

      <template #footer>
        <div class="fa-picker-footer">
          <div class="fa-picker-footer-left">
            <template v-if="!isMultiple && pendingList.length">
              <span class="fa-footer-hint">当前已选：</span>
              <el-tag type="primary" effect="light" closable @close="clearPending">
                {{ pendingList[0].label }}
              </el-tag>
            </template>
            <template v-else-if="isMultiple">
              <span class="fa-footer-hint">
                已勾选
                <strong>{{ pendingList.length }}</strong>
                条记录（支持跨页保留）
              </span>
            </template>
            <template v-else>
              <span class="fa-footer-hint">单击行选中，双击可直接确认</span>
            </template>
          </div>
          <div class="fa-picker-footer-right">
            <el-button @click="visible = false">取消</el-button>
            <el-button type="primary" @click="confirmSelection">保存</el-button>
          </div>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<style lang="scss" scoped>
.fa-picker-host {
  display: inline-block;
  width: 100%;
}

.fa-picker-trigger {
  min-height: 32px;
  width: 100%;
  box-sizing: border-box;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 3px 10px;
  border-radius: var(--fa-radius);
  border: 1px solid var(--el-border-color, #dcdfe6);
  background: var(--fa-bg-surface);
  cursor: pointer;
  transition: border-color 0.18s ease;
}

.fa-picker-trigger:hover:not(.is-disabled) {
  border-color: var(--fa-primary);
}

.fa-picker-trigger.is-disabled {
  background: var(--el-disabled-bg-color, #f5f7fa);
  cursor: not-allowed;
  opacity: 0.72;
}

.fa-picker-content {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px;
  flex: 1;
  min-width: 0;
}

.fa-picker-single-text {
  font-size: 14px;
  color: var(--fa-text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.fa-picker-placeholder {
  font-size: 14px;
  color: var(--el-text-color-placeholder, #a8abb2);
}

.fa-picker-suffix {
  display: flex;
  align-items: center;
  gap: 4px;
  color: var(--fa-text-muted);
  flex-shrink: 0;
}

.fa-picker-clear {
  display: none;
  cursor: pointer;
}

.fa-picker-trigger.has-value:hover .fa-picker-clear {
  display: inline-flex;
}

.fa-picker-clear:hover {
  color: var(--fa-primary);
}

/* 弹窗内部视觉风格与主系统统一 */
.fa-picker-header {
  display: flex;
  align-items: center;
  gap: 10px;
}

.fa-picker-bar {
  width: 3px;
  height: 15px;
  border-radius: 2px;
  background: var(--fa-primary);
}

.fa-picker-title {
  font-size: 15.5px;
  font-weight: 600;
  color: var(--fa-text-primary);
}

.fa-picker-body {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.fa-picker-search-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px;
  padding: 10px 14px;
  border-radius: var(--fa-radius);
  background: var(--fa-bg-subtle);
  border: 1px solid var(--fa-border);
}

.fa-picker-search-inputs {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.fa-picker-search-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.fa-picker-selected-bar {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 14px;
  border-radius: var(--fa-radius);
  background: var(--fa-primary-soft);
  border: 1px solid color-mix(in srgb, var(--fa-primary) 24%, var(--fa-border));
}

.fa-selected-label {
  font-size: 13px;
  font-weight: 600;
  color: var(--fa-primary);
  white-space: nowrap;
}

.fa-selected-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  flex: 1;
}

.fa-picker-table-card {
  border: 1px solid var(--fa-border);
  border-radius: var(--fa-radius);
  background: var(--fa-bg-surface);
  overflow: hidden;
}

.fa-picker-table-card :deep(.el-table th.el-table__cell) {
  background: color-mix(in srgb, var(--fa-primary) 5%, var(--fa-bg-subtle)) !important;
  color: var(--fa-text-primary);
  font-weight: 600;
}

.fa-picker-table-card :deep(.el-table__row) {
  cursor: pointer;
}

.fa-picker-table-card :deep(.fa-picker-row-selected > td.el-table__cell) {
  background: var(--fa-primary-soft) !important;
}

.fa-picker-radio {
  margin-right: 0;
}

.fa-picker-radio :deep(.el-radio__label) {
  display: none;
}

.fa-picker-pager-bar {
  padding: 8px 14px;
  border-top: 1px solid var(--fa-border);
  background: var(--fa-bg-subtle);
}

.fa-picker-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.fa-picker-footer-left {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}

.fa-footer-hint {
  font-size: 13px;
  color: var(--fa-text-muted);
}

.fa-footer-hint strong {
  color: var(--fa-primary);
}

.fa-picker-footer-right {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}
</style>
