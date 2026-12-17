import type { LstabFullConfig } from '@/api/cmpt'

export interface StaticOptionItem {
  label: string
  value: string
  tagType: '' | 'primary' | 'success' | 'warning' | 'danger' | 'info'
}

export interface FilterCondItem {
  field: string
  op: string
  value: string
}

export const DATA_SCOPE_OPTIONS = [
  { label: '全部数据', value: '1' },
  { label: '自定机构', value: '2' },
  { label: '仅本机构', value: '3' },
  { label: '本机构及以下', value: '4' },
  { label: '仅本人数据', value: '5' }
]

export const RULE_VAR_CHIPS = [
  { label: '当前用户ID', val: '#{user.id}' },
  { label: '当前账号', val: '#{user.username}' },
  { label: '当前机构ID', val: '#{user.orgId}' },
  { label: '当前机构编码', val: '#{user.orgCode}' }
]

export const TAG_COLOR_OPTIONS: Array<{ label: string; value: StaticOptionItem['tagType']; color: string }> =
  [
    { label: '主题蓝', value: 'primary', color: '#2563eb' },
    { label: '成功绿', value: 'success', color: '#16a34a' },
    { label: '警告橙', value: 'warning', color: '#d97706' },
    { label: '危险红', value: 'danger', color: '#dc2626' },
    { label: '中性灰', value: 'info', color: '#64748b' },
    { label: '默认色', value: '', color: '#94a3b8' }
  ]

export const FILTER_OP_OPTIONS = [
  { label: '等于 (=)', value: 'EQ' },
  { label: '不等于 (!=)', value: 'NE' },
  { label: '包含 (LIKE)', value: 'LIKE' },
  { label: '大于等于 (>=)', value: 'GTE' },
  { label: '小于等于 (<=)', value: 'LTE' },
  { label: '多值 (逗号分隔)', value: 'IN' }
]

export function createEmptyLstabForm(): LstabFullConfig {
  return {
    id: '',
    listCode: '',
    listName: '',
    resId: '',
    rowKey: 'id',
    showSearch: true,
    queryCols: 4,
    showIndex: true,
    showSelection: false,
    showPager: true,
    pageSize: 20,
    pageSizes: '10,20,50,100',
    defaultSortField: '',
    defaultSortOrder: 'DESC',
    enableExport: true,
    allowWrite: false,
    showSummary: false,
    operColWidth: 160,
    fixedOper: true,
    builtin: false,
    disabled: false,
    remark: '',
    columns: [],
    queryFields: [],
    filters: [],
    actions: [],
    rules: []
  }
}

export function moveItem<T>(arr: T[], idx: number, delta: number) {
  const target = idx + delta
  if (target < 0 || target >= arr.length) return
  const [item] = arr.splice(idx, 1)
  arr.splice(target, 0, item)
}

export function parseOrgIds(raw?: string): string[] {
  if (!raw || !raw.trim()) return []
  try {
    const arr = JSON.parse(raw)
    return Array.isArray(arr) ? arr.map(String) : []
  } catch {
    return []
  }
}

export function parseStaticOptions(raw?: string): StaticOptionItem[] {
  if (!raw || !raw.trim()) return []
  try {
    const arr = JSON.parse(raw)
    if (!Array.isArray(arr)) return []
    return arr.map((item) => ({
      label: String(item.label ?? ''),
      value: String(item.value ?? ''),
      tagType: (item.tagType ?? '') as StaticOptionItem['tagType']
    }))
  } catch {
    return []
  }
}

export function parseFilterConditions(raw?: string): FilterCondItem[] {
  if (!raw || !raw.trim()) return []
  try {
    const arr = JSON.parse(raw)
    if (!Array.isArray(arr)) return []
    return arr.map((item) => ({
      field: String(item.field ?? ''),
      op: String(item.op ?? 'EQ'),
      value: Array.isArray(item.value) ? item.value.join(',') : String(item.value ?? '')
    }))
  } catch {
    return []
  }
}

export function formatOpSymbol(op: string): string {
  const map: Record<string, string> = { EQ: '=', NE: '≠', LIKE: '含', GTE: '≥', LTE: '≤', IN: '∈' }
  return map[op] || op
}
