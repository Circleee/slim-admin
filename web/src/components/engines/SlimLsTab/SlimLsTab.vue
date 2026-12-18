<script setup lang="ts">
import { computed, onMounted, reactive, ref, useSlots, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ArrowDown } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  deleteLstabRuntimeRowsApi,
  exportLstabRuntimeExcel,
  fetchLstabRuntimeConfig,
  queryLstabRuntimeData,
  type RuntimeAction,
  type RuntimeColumn,
  type RuntimeConfig,
  type RuntimeFilterItem
} from '@/api/cmpt'
import { http, type HttpError } from '@/api/http'
import { useUserStore } from '@/stores/user'
import SlimDictSelect from '@/components/common/SlimDictSelect.vue'
import SlimOrgTreeSelect from '@/components/common/SlimOrgTreeSelect.vue'
import SlimPageShell from '@/components/common/SlimPageShell.vue'
import SlimLsTabColumnSetting from './SlimLsTabColumnSetting.vue'
import SlimLsTabDetailDrawer from './SlimLsTabDetailDrawer.vue'
import SlimLsTabFormDrawer from './SlimLsTabFormDrawer.vue'

const props = withDefaults(
  defineProps<{
    /** 列表模型唯一编码（listCode） */
    code: string
    /** 透传给 SQL 模板 #{params.xxx} 的额外参数 */
    extraParams?: Record<string, unknown>
    /** 覆盖列表标题（默认取模型名称） */
    title?: string
    /** 初始化完成后自动加载数据 */
    autoLoad?: boolean
    /** 是否撑满父容器高度并固定表头（嵌入长文档页时可设为 false） */
    fillHeight?: boolean
    /** 表格滚动高度（默认 100% 适配 fillHeight；嵌入时可传如 420px） */
    tableHeight?: string
  }>(),
  {
    autoLoad: true,
    fillHeight: true,
    tableHeight: '100%'
  }
)

const emit = defineEmits<{
  (
    e: 'action',
    payload: {
      code: string
      action?: RuntimeAction
      row?: Record<string, unknown>
      selection: Record<string, unknown>[]
    }
  ): void
  (e: 'row-click', row: Record<string, unknown>): void
  (e: 'selection-change', rows: Record<string, unknown>[]): void
  (e: 'loaded', payload: { rows: Record<string, unknown>[]; total: number }): void
}>()

const router = useRouter()
const slots = useSlots()
const userStore = useUserStore()

const isSuperAdmin = computed(
  () => userStore.roles.includes('ROLE_ADMIN') || userStore.permissions.includes('*')
)

function openListConfigPage() {
  if (!config.value?.id) return
  void router.push({
    path: '/cmpt/lstab',
    query: { editId: config.value.id }
  })
}

const cfgLoading = ref(false)
const dataLoading = ref(false)
const exporting = ref(false)
const config = ref<RuntimeConfig | null>(null)
const errorMsg = ref('')

const rows = ref<Record<string, unknown>[]>([])
const summaryData = ref<Record<string, unknown>>({})
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(20)
const sortField = ref('')
const sortOrder = ref('')
const selection = ref<Record<string, unknown>[]>([])
const customColumns = ref<RuntimeColumn[] | null>(null)

const detailDrawerRef = ref<InstanceType<typeof SlimLsTabDetailDrawer> | null>(null)
const formDrawerRef = ref<InstanceType<typeof SlimLsTabFormDrawer> | null>(null)

const queryModel = reactive<Record<string, string | string[]>>({})
const activeFilterByGroup = reactive<Record<string, string>>({})

const WRITE_ACTION_TYPES = new Set(['OPEN_CREATE', 'OPEN_EDIT', 'DELETE_ROW'])

const visibleColumns = computed(() => {
  if (customColumns.value !== null) return customColumns.value
  return (config.value?.columns || []).filter((c) => c.visible)
})
const visibleQueryFields = computed(() => (config.value?.queryFields || []).filter((q) => q.visible))
const isMultiRowSearch = computed(() => {
  const totalSpan = visibleQueryFields.value.reduce(
    (sum, q) => sum + (q.controlType === 'DATETIME_RANGE' ? 2 : 1),
    0
  )
  return totalSpan > 3
})

const effectiveToolbarActions = computed(() =>
  (config.value?.toolbarActions || []).filter(
    (a) => !WRITE_ACTION_TYPES.has(a.actionType) || Boolean(config.value?.allowWrite)
  )
)

const effectiveRowActions = computed(() =>
  (config.value?.rowActions || []).filter(
    (a) => !WRITE_ACTION_TYPES.has(a.actionType) || Boolean(config.value?.allowWrite)
  )
)

const ROW_ACTION_INLINE_LIMIT = 3
const inlineRowActions = computed(() =>
  effectiveRowActions.value.length > ROW_ACTION_INLINE_LIMIT
    ? effectiveRowActions.value.slice(0, ROW_ACTION_INLINE_LIMIT - 1)
    : effectiveRowActions.value
)
const overflowRowActions = computed(() =>
  effectiveRowActions.value.length > ROW_ACTION_INLINE_LIMIT
    ? effectiveRowActions.value.slice(ROW_ACTION_INLINE_LIMIT - 1)
    : []
)
const resolvedOperColWidth = computed(() => {
  const configured = config.value?.operColWidth || 0
  const items = inlineRowActions.value
  const itemCount = items.length + (overflowRowActions.value.length > 0 ? 1 : 0)
  if (itemCount === 0) return configured || 160
  let estimated = 28 + Math.max(0, itemCount - 1) * 10
  for (const act of items) {
    estimated += Math.max(2, (act.actionName || '').length) * 15 + 12
  }
  if (overflowRowActions.value.length > 0) {
    estimated += 56
  }
  return Math.max(configured, Math.max(120, estimated))
})

const hasSummaryRow = computed(() =>
  Boolean(
    config.value?.showSummary &&
    config.value.columns.some((c) => Boolean(c.summaryType && c.summaryType !== 'NONE'))
  )
)

const filterGroups = computed(() => {
  const list = config.value?.quickFilters || []
  const map = new Map<string, RuntimeFilterItem[]>()
  for (const item of list) {
    const g = item.groupName || '快捷筛选'
    if (!map.has(g)) map.set(g, [])
    map.get(g)!.push(item)
  }
  return Array.from(map.entries()).map(([groupName, items]) => ({ groupName, items }))
})

const hasRowActions = computed(() =>
  Boolean(config.value && (effectiveRowActions.value.length > 0 || slots['row-extra']))
)

const hasToolbar = computed(() =>
  Boolean(
    config.value &&
    (effectiveToolbarActions.value.length > 0 ||
      config.value.enableExport ||
      config.value.columns.length > 0 ||
      slots['toolbar-extra'])
  )
)

const hasSearchBar = computed(() =>
  Boolean(config.value && config.value.showSearch && visibleQueryFields.value.length > 0)
)

function initQueryState(cfg: RuntimeConfig) {
  for (const k of Object.keys(queryModel)) delete queryModel[k]
  for (const q of cfg.queryFields) {
    if (q.controlType === 'DATE_RANGE' || q.controlType === 'DATETIME_RANGE') {
      queryModel[q.fieldName] = []
    } else if (q.controlType === 'NUMBER_RANGE') {
      queryModel[q.fieldName] = ['', '']
    } else {
      queryModel[q.fieldName] = q.defaultValue || ''
    }
  }
  for (const k of Object.keys(activeFilterByGroup)) delete activeFilterByGroup[k]
  const grouped = new Map<string, RuntimeFilterItem[]>()
  for (const f of cfg.quickFilters) {
    const g = f.groupName || '快捷筛选'
    if (!grouped.has(g)) grouped.set(g, [])
    grouped.get(g)!.push(f)
  }
  for (const [g, items] of grouped.entries()) {
    const def = items.find((i) => i.isDefault) || items[0]
    if (def) activeFilterByGroup[g] = def.id
  }
}

async function loadConfig() {
  if (!props.code) return
  cfgLoading.value = true
  errorMsg.value = ''
  try {
    const cfg = await fetchLstabRuntimeConfig(props.code)
    customColumns.value = null
    summaryData.value = {}
    config.value = cfg
    pageSize.value = cfg.pageSize || 20
    sortField.value = cfg.defaultSortField || ''
    sortOrder.value = cfg.defaultSortOrder || ''
    initQueryState(cfg)
    if (props.autoLoad) {
      await loadData(true)
    }
  } catch (err: unknown) {
    errorMsg.value = err instanceof Error ? err.message : '加载列表配置失败'
  } finally {
    cfgLoading.value = false
  }
}

function buildQueryParams(): Record<string, unknown> {
  const out: Record<string, unknown> = {}
  for (const [k, v] of Object.entries(queryModel)) {
    if (v === null || v === undefined || v === '') continue
    if (Array.isArray(v)) {
      const nonEmpty = v.filter((x) => x !== null && x !== undefined && x !== '')
      if (nonEmpty.length === 0) continue
      out[k] = v
    } else {
      out[k] = v
    }
  }
  return out
}

function buildFilterIds(): string[] {
  return Object.values(activeFilterByGroup).filter(Boolean)
}

async function loadData(resetPage = false) {
  if (!config.value) return
  if (resetPage) pageNum.value = 1
  dataLoading.value = true
  try {
    const res = await queryLstabRuntimeData({
      listCode: config.value.listCode,
      pageNum: pageNum.value,
      pageSize: pageSize.value,
      queryParams: buildQueryParams(),
      filterIds: buildFilterIds(),
      sortField: sortField.value || undefined,
      sortOrder: sortOrder.value || undefined,
      extraParams: props.extraParams
    })
    rows.value = res.records || []
    summaryData.value = res.summary || {}
    total.value = res.total || 0
    emit('loaded', { rows: rows.value, total: total.value })
  } catch (err: unknown) {
    const httpErr = err as HttpError | null
    if (httpErr?.code !== 401 && !(err instanceof Error && err.message === '')) {
      ElMessage.error(err instanceof Error && err.message ? err.message : '加载列表数据失败')
    }
  } finally {
    dataLoading.value = false
  }
}

function handleSearch() {
  void loadData(true)
}

function handleReset() {
  if (!config.value) return
  initQueryState(config.value)
  sortField.value = config.value.defaultSortField || ''
  sortOrder.value = config.value.defaultSortOrder || ''
  void loadData(true)
}

function handleSortChange(sort: { prop?: string; order?: string | null }) {
  if (!sort.prop || !sort.order) {
    sortField.value = config.value?.defaultSortField || ''
    sortOrder.value = config.value?.defaultSortOrder || ''
  } else {
    sortField.value = sort.prop
    sortOrder.value = sort.order === 'ascending' ? 'ASC' : 'DESC'
  }
  void loadData(true)
}

function handleSelectionChange(val: Record<string, unknown>[]) {
  selection.value = val
  emit('selection-change', val)
}

function resolveTagType(val?: unknown): 'primary' | 'success' | 'warning' | 'danger' | 'info' {
  const s = String(val ?? '')
  if (s === 'primary' || s === 'success' || s === 'warning' || s === 'danger' || s === 'info') {
    return s
  }
  return 'info'
}

function resolveColumnAlign(val?: string): 'left' | 'center' | 'right' {
  if (val === 'center' || val === 'right') return val
  return 'left'
}

function resolveBtnType(val?: string): 'primary' | 'success' | 'warning' | 'danger' | 'info' | 'default' {
  if (val === 'primary' || val === 'success' || val === 'warning' || val === 'danger' || val === 'info') {
    return val
  }
  return 'default'
}

function resolveDropdownItemStyle(act: RuntimeAction): Record<string, string> | undefined {
  if (act.btnType === 'danger') return { color: 'var(--el-color-danger)' }
  if (act.btnType === 'warning') return { color: 'var(--el-color-warning)' }
  if (act.btnType === 'success') return { color: 'var(--el-color-success)' }
  return undefined
}

function formatDisplayValue(col: RuntimeColumn, row: Record<string, unknown>): string {
  const label = row[`${col.fieldName}__label`]
  if (label !== undefined && label !== null && label !== '') {
    return String(label)
  }
  const raw = row[col.fieldName]
  if (raw === null || raw === undefined || raw === '') return '-'
  if (col.renderType === 'DATE' && typeof raw === 'string' && raw.length >= 10) {
    return raw.slice(0, 10)
  }
  if (col.renderType === 'NUMBER' && !Number.isNaN(Number(raw))) {
    if (col.formatExpr === '0.00') return Number(raw).toFixed(2)
    if (col.formatExpr === '0,0') return Number(raw).toLocaleString()
  }
  return String(raw)
}

function interpolateTarget(tpl: string, row?: Record<string, unknown>): string {
  if (!tpl || !row) return tpl
  return tpl.replace(/\$\{([^}]+)}/g, (_, key: string) => {
    const v = row[key.trim()]
    return v === undefined || v === null ? '' : encodeURIComponent(String(v))
  })
}

function formatSummaryNumber(val: unknown, formatExpr?: string): string {
  const num = Number(val)
  if (Number.isNaN(num)) return String(val ?? '')
  if (formatExpr === '0.00') return num.toFixed(2)
  if (formatExpr === '0,0') return num.toLocaleString()
  return Number.isInteger(num) ? num.toLocaleString() : Number(num.toFixed(2)).toLocaleString()
}

function getTableSummaries(param: {
  columns: Array<{ property?: string }>
  data: Record<string, unknown>[]
}): string[] {
  const colMetaMap = new Map((config.value?.columns || []).map((c) => [c.fieldName, c]))
  return param.columns.map((tableCol, idx) => {
    if (idx === 0) return '合计'
    const prop = tableCol.property
    if (!prop) return ''
    const meta = colMetaMap.get(prop)
    const sumType = (meta?.summaryType || '').toUpperCase()
    if (!meta || !sumType || sumType === 'NONE') return ''

    let val = summaryData.value[prop]
    if (val === undefined || val === null) {
      if (sumType === 'COUNT') {
        val = param.data.filter((r) => r[prop] !== null && r[prop] !== undefined && r[prop] !== '').length
      } else {
        const nums = param.data.map((r) => Number(r[prop])).filter((n) => !Number.isNaN(n))
        const sum = nums.reduce((acc, n) => acc + n, 0)
        val = sumType === 'AVG' ? (nums.length ? sum / nums.length : 0) : sum
      }
    }

    if (sumType === 'COUNT') return `${formatSummaryNumber(val)} 条`
    if (sumType === 'AVG') return `均值 ${formatSummaryNumber(val, meta.formatExpr || '0.00')}`
    return formatSummaryNumber(val, meta.formatExpr)
  })
}

async function handleBuiltInDelete(action: RuntimeAction, row?: Record<string, unknown>) {
  if (!config.value) return
  const pkCol = config.value.rowKey || 'id'
  const pkValues = row ? [row[pkCol]] : selection.value.map((r) => r[pkCol])
  const validPks = pkValues.filter((v) => v !== null && v !== undefined && v !== '')
  if (!validPks.length) {
    ElMessage.warning('请先勾选需要删除的记录')
    return
  }
  const promptText = action.confirmText
    ? interpolateTarget(action.confirmText, row)
    : row
      ? '确认删除当前记录吗？'
      : `确认批量删除已勾选的 ${validPks.length} 条记录吗？`
  try {
    await ElMessageBox.confirm(promptText, action.actionName || '删除确认', {
      confirmButtonText: '确认删除',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }
  try {
    await deleteLstabRuntimeRowsApi({
      listCode: config.value.listCode,
      pkValues: validPks
    })
    ElMessage.success('删除成功')
    if (rows.value.length <= validPks.length && pageNum.value > 1) {
      pageNum.value -= 1
    }
    await loadData()
  } catch (err: unknown) {
    const httpErr = err as HttpError | null
    if (httpErr?.code !== 401 && !(err instanceof Error && err.message === '')) {
      ElMessage.error(err instanceof Error && err.message ? err.message : '删除失败')
    }
  }
}

async function handleAction(action: RuntimeAction, row?: Record<string, unknown>) {
  if (action.actionType === 'EXPORT') {
    await handleExport()
    return
  }
  if (action.actionType === 'OPEN_DETAIL') {
    if (row) detailDrawerRef.value?.open(row)
    return
  }
  if (action.actionType === 'OPEN_CREATE') {
    formDrawerRef.value?.openCreate()
    return
  }
  if (action.actionType === 'OPEN_EDIT') {
    if (row) formDrawerRef.value?.openEdit(row)
    return
  }
  if (action.actionType === 'DELETE_ROW') {
    await handleBuiltInDelete(action, row)
    return
  }
  if (action.confirmText) {
    try {
      await ElMessageBox.confirm(interpolateTarget(action.confirmText, row), action.actionName, {
        confirmButtonText: '确定',
        cancelButtonText: '取消',
        type: 'warning'
      })
    } catch {
      return
    }
  }
  if (action.actionType === 'ROUTE' && action.actionTarget) {
    await router.push(interpolateTarget(action.actionTarget, row))
    return
  }
  if (action.actionType === 'URL' && action.actionTarget) {
    window.open(interpolateTarget(action.actionTarget, row), '_blank', 'noopener')
    return
  }
  if (action.actionType === 'DELETE_API' && action.actionTarget) {
    try {
      await http.delete(interpolateTarget(action.actionTarget, row))
      ElMessage.success(`${action.actionName}成功`)
      await loadData()
    } catch (err: unknown) {
      ElMessage.error(err instanceof Error ? err.message : `${action.actionName}失败`)
    }
    return
  }
  if (action.actionType === 'API_POST' && action.actionTarget) {
    try {
      await http.post(interpolateTarget(action.actionTarget, row), row || {})
      ElMessage.success(`${action.actionName}成功`)
      await loadData()
    } catch (err: unknown) {
      ElMessage.error(err instanceof Error ? err.message : `${action.actionName}失败`)
    }
    return
  }
  emit('action', { code: action.actionCode, action, row, selection: selection.value })
}

function handleLinkClick(col: RuntimeColumn, row: Record<string, unknown>) {
  emit('action', { code: `link:${col.fieldName}`, row, selection: selection.value })
}

async function handleExport() {
  if (!config.value) return
  exporting.value = true
  try {
    await exportLstabRuntimeExcel({
      listCode: config.value.listCode,
      pageNum: 1,
      pageSize: 10000,
      queryParams: buildQueryParams(),
      filterIds: buildFilterIds(),
      sortField: sortField.value || undefined,
      sortOrder: sortOrder.value || undefined,
      extraParams: props.extraParams
    })
    ElMessage.success('导出文件已开始下载')
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '导出失败')
  } finally {
    exporting.value = false
  }
}

watch(
  () => props.code,
  () => {
    void loadConfig()
  }
)

watch(
  () => props.extraParams,
  () => {
    if (config.value) void loadData(true)
  },
  { deep: true }
)

onMounted(() => {
  void loadConfig()
})

defineExpose({
  reload: (resetPage = false) => loadData(resetPage),
  reset: handleReset,
  getSelection: () => selection.value,
  getConfig: () => config.value,
  exportData: handleExport,
  openDetail: (row: Record<string, unknown>) => detailDrawerRef.value?.open(row),
  openCreate: () => formDrawerRef.value?.openCreate(),
  openEdit: (row: Record<string, unknown>) => formDrawerRef.value?.openEdit(row)
})
</script>

<template>
  <div v-loading="cfgLoading" class="ls-tab-root" :class="{ 'is-fill': fillHeight }">
    <div v-if="errorMsg" class="slim-card ls-tab-error">
      <el-empty :description="errorMsg">
        <el-button type="primary" @click="loadConfig">重新加载</el-button>
      </el-empty>
    </div>

    <SlimPageShell
      v-else-if="config"
      v-model:page-num="pageNum"
      v-model:page-size="pageSize"
      :title="title || config.listName"
      :total="total"
      :show-pager="config.showPager"
      :page-sizes="config.pageSizes"
      :fill-height="fillHeight"
      @page-change="loadData()"
    >
      <!-- 动态查询条件区 -->
      <template v-if="hasSearchBar" #filter>
        <div class="ls-search-grid">
          <div
            v-for="(q, idx) in visibleQueryFields"
            :key="`${q.fieldName}_${idx}`"
            class="ls-search-item"
            :class="{ 'is-span-2': q.controlType === 'DATETIME_RANGE' }"
          >
            <label class="ls-search-label" :title="q.label">{{ q.label }}</label>
            <div class="ls-search-control">
              <slot
                v-if="slots[`query:${q.fieldName}`]"
                :name="`query:${q.fieldName}`"
                :model="queryModel"
                :field="q"
                :search="handleSearch"
              />

              <SlimDictSelect
                v-else-if="q.controlType === 'DICT_SELECT' && q.dictType"
                v-model="queryModel[q.fieldName] as string"
                :dict-type="q.dictType"
                :placeholder="q.placeholder || q.label"
                width="100%"
                @change="handleSearch"
              />

              <SlimOrgTreeSelect
                v-else-if="q.controlType === 'ORG_SELECT'"
                v-model="queryModel[q.fieldName] as string"
                :placeholder="q.placeholder || q.label"
                width="100%"
                @change="handleSearch"
              />

              <el-select
                v-else-if="q.controlType === 'SELECT'"
                v-model="queryModel[q.fieldName] as string"
                :placeholder="q.placeholder || q.label"
                clearable
                style="width: 100%"
                @change="handleSearch"
              >
                <el-option
                  v-for="opt in q.staticOptions"
                  :key="opt.value"
                  :label="opt.label"
                  :value="opt.value"
                />
              </el-select>

              <el-date-picker
                v-else-if="q.controlType === 'DATE'"
                v-model="queryModel[q.fieldName] as string"
                type="date"
                value-format="YYYY-MM-DD"
                :placeholder="q.placeholder || q.label"
                style="width: 100%"
                @change="handleSearch"
              />

              <el-date-picker
                v-else-if="q.controlType === 'DATE_RANGE'"
                v-model="queryModel[q.fieldName] as string[]"
                type="daterange"
                value-format="YYYY-MM-DD"
                range-separator="至"
                :start-placeholder="`${q.label}开始`"
                :end-placeholder="`${q.label}结束`"
                style="width: 100%"
                @change="handleSearch"
              />

              <el-date-picker
                v-else-if="q.controlType === 'DATETIME_RANGE'"
                v-model="queryModel[q.fieldName] as string[]"
                type="datetimerange"
                value-format="YYYY-MM-DD HH:mm:ss"
                range-separator="至"
                :start-placeholder="`${q.label}开始`"
                :end-placeholder="`${q.label}结束`"
                style="width: 100%"
                @change="handleSearch"
              />

              <div v-else-if="q.controlType === 'NUMBER_RANGE'" class="num-range-box">
                <el-input
                  v-model="(queryModel[q.fieldName] as string[])[0]"
                  :placeholder="`${q.label}起`"
                  @keyup.enter="handleSearch"
                />
                <span class="range-sep">-</span>
                <el-input
                  v-model="(queryModel[q.fieldName] as string[])[1]"
                  :placeholder="`${q.label}止`"
                  @keyup.enter="handleSearch"
                />
              </div>

              <el-input
                v-else
                v-model="queryModel[q.fieldName] as string"
                :placeholder="q.placeholder || `请输入${q.label}`"
                clearable
                style="width: 100%"
                @keyup.enter="handleSearch"
              />
            </div>
          </div>

          <div class="ls-search-actions" :class="{ 'is-centered': isMultiRowSearch }">
            <el-button type="primary" @click="handleSearch">查询</el-button>
            <el-button @click="handleReset">重置</el-button>
          </div>
        </div>
      </template>

      <!-- 表格标题栏右侧工具按钮 -->
      <template v-if="hasToolbar" #header-right>
        <div class="ls-header-tools">
          <el-button
            v-for="act in effectiveToolbarActions"
            :key="act.id"
            :type="resolveBtnType(act.btnType)"
            :icon="act.icon || undefined"
            @click="handleAction(act)"
          >
            {{ act.actionName }}
          </el-button>
          <slot name="toolbar-extra" :selection="selection" />
          <el-button v-if="config.enableExport" :loading="exporting" @click="handleExport">
            导出数据
          </el-button>
          <SlimLsTabColumnSetting
            v-if="config.columns.length"
            :list-code="config.listCode"
            :columns="config.columns"
            @change="(cols) => (customColumns = cols)"
          />
        </div>
      </template>

      <!-- 表头右侧快捷筛选胶囊 -->
      <template v-if="filterGroups.length" #header-extra>
        <div class="quick-filter-wrap">
          <div v-for="grp in filterGroups" :key="grp.groupName" class="quick-filter-group">
            <el-radio-group v-model="activeFilterByGroup[grp.groupName]" @change="loadData(true)">
              <el-radio-button v-for="item in grp.items" :key="item.id" :value="item.id">
                {{ item.label }}
              </el-radio-button>
            </el-radio-group>
          </div>
        </div>
      </template>

      <!-- 主数据表格 -->
      <el-table
        v-loading="dataLoading"
        :data="rows"
        :row-key="config.rowKey"
        :height="tableHeight"
        :show-summary="hasSummaryRow"
        :summary-method="getTableSummaries"
        stripe
        style="width: 100%"
        @sort-change="handleSortChange"
        @selection-change="handleSelectionChange"
        @row-click="(r: Record<string, unknown>) => emit('row-click', r)"
      >
        <el-table-column v-if="config.showSelection" type="selection" width="48" align="center" />
        <el-table-column
          v-if="config.showIndex"
          type="index"
          label="序号"
          width="64"
          align="center"
          :index="(idx: number) => (pageNum - 1) * pageSize + idx + 1"
        />

        <el-table-column
          v-for="col in visibleColumns"
          :key="col.fieldName"
          :prop="col.fieldName"
          :label="col.label"
          :width="col.width || undefined"
          :min-width="col.minWidth || (!col.width ? '120' : undefined)"
          :align="resolveColumnAlign(col.align)"
          :fixed="col.fixed === 'left' || col.fixed === 'right' ? col.fixed : false"
          :sortable="col.sortable ? 'custom' : false"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            <slot
              v-if="slots[`col:${col.fieldName}`]"
              :name="`col:${col.fieldName}`"
              :row="row"
              :value="row[col.fieldName]"
              :label="formatDisplayValue(col, row)"
              :column="col"
            />
            <el-tag
              v-else-if="col.renderType === 'TAG'"
              :type="resolveTagType(row[`${col.fieldName}__tagType`])"
              effect="light"
            >
              {{ formatDisplayValue(col, row) }}
            </el-tag>
            <el-button
              v-else-if="col.renderType === 'LINK'"
              link
              type="primary"
              @click.stop="handleLinkClick(col, row)"
            >
              {{ formatDisplayValue(col, row) }}
            </el-button>
            <span
              v-else
              :class="{
                'slim-mono':
                  col.renderType === 'DATETIME' || col.renderType === 'DATE' || col.renderType === 'NUMBER'
              }"
            >
              {{ formatDisplayValue(col, row) }}
            </span>
          </template>
        </el-table-column>

        <el-table-column
          v-if="hasRowActions"
          label="操作"
          :width="resolvedOperColWidth"
          :fixed="config.fixedOper ? 'right' : false"
          align="center"
        >
          <template #default="{ row }">
            <div class="ls-row-actions">
              <el-button
                v-for="act in inlineRowActions"
                :key="act.id"
                link
                :type="resolveBtnType(act.btnType)"
                @click.stop="handleAction(act, row)"
              >
                {{ act.actionName }}
              </el-button>
              <el-dropdown v-if="overflowRowActions.length" trigger="click" @click.stop>
                <el-button link type="primary" class="ls-more-btn" @click.stop>
                  <span>更多</span>
                  <el-icon class="ls-more-icon"><ArrowDown /></el-icon>
                </el-button>
                <template #dropdown>
                  <el-dropdown-menu>
                    <el-dropdown-item
                      v-for="(act, idx) in overflowRowActions"
                      :key="act.id"
                      :divided="
                        idx > 0 &&
                        act.btnType === 'danger' &&
                        overflowRowActions[idx - 1]?.btnType !== 'danger'
                      "
                      :style="resolveDropdownItemStyle(act)"
                      @click="handleAction(act, row)"
                    >
                      {{ act.actionName }}
                    </el-dropdown-item>
                  </el-dropdown-menu>
                </template>
              </el-dropdown>
              <slot name="row-extra" :row="row" />
            </div>
          </template>
        </el-table-column>
      </el-table>

      <template v-if="isSuperAdmin && config?.id" #pager-extra>
        <el-tooltip content="配置当前列表模型" placement="top" :show-after="200">
          <button
            type="button"
            class="ls-tab-admin-setting"
            aria-label="配置当前列表模型"
            @click="openListConfigPage"
          >
            <el-icon :size="16"><Setting /></el-icon>
          </button>
        </el-tooltip>
      </template>

      <template #extra>
        <SlimLsTabDetailDrawer ref="detailDrawerRef" :config="config" />
        <SlimLsTabFormDrawer ref="formDrawerRef" :config="config" @saved="loadData()" />
      </template>
    </SlimPageShell>
  </div>
</template>

<style lang="scss" scoped>
.ls-tab-root {
  width: 100%;

  :deep(.slim-filter-left) {
    flex: 1;
    min-width: 0;
  }

  :deep(.slim-panel-head) {
    flex-wrap: wrap;
    row-gap: 8px;
  }
}
.ls-tab-root.is-fill {
  height: 100%;
  min-height: 0;
  display: flex;
  flex-direction: column;
}
.ls-tab-error {
  padding: 28px 16px;
}
.ls-search-grid {
  width: 100%;
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 10px 16px;
  align-items: center;
}
.ls-search-item {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;

  &.is-span-2 {
    grid-column: span 2;
  }
}
.ls-search-label {
  flex-shrink: 0;
  width: 76px;
  text-align: right;
  color: var(--slim-text-secondary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.ls-search-control {
  flex: 1;
  min-width: 0;

  :deep(.el-date-editor.el-input__wrapper) {
    width: 100%;
    box-sizing: border-box;
  }
}
.ls-search-actions {
  grid-column: -2 / -1;
  justify-self: end;
  display: flex;
  align-items: center;
  gap: 8px;
  white-space: nowrap;

  &.is-centered {
    grid-column: 1 / -1;
    justify-self: center;
    padding-top: 2px;
  }
}
.ls-header-tools {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}
.ls-row-actions {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-wrap: nowrap;
  white-space: nowrap;
  gap: 10px;

  :deep(.el-button + .el-button) {
    margin-left: 0;
  }
}
.ls-more-btn {
  display: inline-flex;
  align-items: center;
}
.ls-more-icon {
  margin-left: 2px;
}
.quick-filter-wrap {
  display: inline-flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
  margin-left: 8px;
}
.num-range-box {
  display: flex;
  align-items: center;
  gap: 6px;
  width: 100%;

  :deep(.el-input) {
    flex: 1;
    min-width: 0;
  }
}
.range-sep {
  color: var(--slim-text-muted);
  flex-shrink: 0;
}
@media (max-width: 1280px) {
  .ls-search-grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}
@media (max-width: 900px) {
  .ls-search-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
@media (max-width: 640px) {
  .ls-search-grid {
    grid-template-columns: 1fr;
  }
  .ls-search-item.is-span-2 {
    grid-column: auto;
  }
  .ls-search-actions {
    grid-column: 1 / -1;
    justify-self: center;
  }
}
.ls-tab-admin-setting {
  width: 32px;
  height: 32px;
  border-radius: var(--slim-radius);
  border: 1px solid var(--slim-border);
  background: var(--slim-bg-surface);
  color: var(--slim-text-secondary);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  transition:
    color 0.16s ease,
    border-color 0.16s ease,
    background-color 0.16s ease;

  &:hover {
    color: var(--slim-primary);
    border-color: var(--slim-primary);
    background: var(--slim-primary-soft);
  }
}
</style>
