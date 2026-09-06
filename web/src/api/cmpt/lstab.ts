import { http } from '../http'
import { saveExcelResponse } from '@/utils/excel'
import type { ApiResponse, PageResult } from './types'

export interface StaticOption {
  label: string
  value: string
  tagType?: string
}

export interface LstabOption {
  id: string
  listCode: string
  listName: string
  resType: string
}

export interface LstabSummary {
  id: string
  listCode: string
  listName: string
  resId: string
  resName: string
  resType: string
  showSearch: boolean
  showPager: boolean
  enableExport: boolean
  allowWrite: boolean
  showSummary: boolean
  disabled: boolean
  remark: string
  createTime: string
}

export interface LstabFieldConfig {
  id?: string
  fieldUsage?: 'COLUMN' | 'QUERY'
  fieldName: string
  label: string
  visible: boolean
  sortNo: number
  width: string
  minWidth: string
  align: string
  fixed: string
  sortable: boolean
  exportable: boolean
  renderType: string
  dictType: string
  staticOptions: string
  formatExpr: string
  queryOp: string
  controlType: string
  defaultValue: string
  placeholder: string
  extraProps?: string
  summaryType?: '' | 'SUM' | 'AVG' | 'COUNT' | string
  detailVisible?: boolean
  formVisible?: boolean
  formRequired?: boolean
  formReadonly?: boolean
  formControlType?: string
}

export interface LstabFilterConfig {
  id?: string
  groupName: string
  label: string
  conditionsJson: string
  isDefault: boolean
  sortNo: number
  disabled: boolean
}

export interface LstabActionConfig {
  id?: string
  actionCode: string
  actionName: string
  position: 'TOOLBAR' | 'ROW' | string
  btnType: string
  icon: string
  actionType: string
  actionTarget: string
  confirmText: string
  permCode: string
  sortNo: number
  disabled: boolean
}

export interface LstabRuleConfig {
  id?: string
  ruleName: string
  roleId: string
  priority: number
  ruleMode: 'ORG_SCOPE' | 'CONDITIONS' | string
  dataScope: string
  orgColumn: string
  userColumn: string
  customOrgIds: string
  conditionsJson: string
  disabled: boolean
}

export interface RuleSimulateResult {
  userId: string
  username: string
  realName: string
  orgName: string
  roleNames: string[]
  bypassed: boolean
  denyAll: boolean
  matchedRuleNames: string[]
  summary: string
  visibleTotal: number
  sampleRows: Record<string, unknown>[]
}

export interface LstabFullConfig {
  id?: string
  listCode: string
  listName: string
  resId: string
  rowKey: string
  showSearch: boolean
  queryCols: number
  showIndex: boolean
  showSelection: boolean
  showPager: boolean
  pageSize: number
  pageSizes: string
  defaultSortField: string
  defaultSortOrder: string
  enableExport: boolean
  allowWrite: boolean
  showSummary: boolean
  operColWidth: number
  fixedOper: boolean
  disabled: boolean
  remark: string
  columns: LstabFieldConfig[]
  queryFields: LstabFieldConfig[]
  filters: LstabFilterConfig[]
  actions: LstabActionConfig[]
  rules?: LstabRuleConfig[]
}

export interface RuntimeColumn {
  fieldName: string
  label: string
  visible: boolean
  width: string
  minWidth: string
  align: string
  fixed: string
  sortable: boolean
  exportable: boolean
  renderType: string
  dictType: string
  staticOptions: StaticOption[]
  formatExpr: string
  summaryType: '' | 'SUM' | 'AVG' | 'COUNT' | string
  detailVisible: boolean
  formVisible: boolean
  formRequired: boolean
  formReadonly: boolean
  formControlType: string
  defaultValue: string
  placeholder: string
  extraProps: string
}

export interface RuntimeQueryField {
  fieldName: string
  label: string
  visible: boolean
  queryOp: string
  controlType: string
  dictType: string
  staticOptions: StaticOption[]
  defaultValue: string
  placeholder: string
}

export interface RuntimeFilterItem {
  id: string
  groupName: string
  label: string
  isDefault: boolean
}

export interface RuntimeAction {
  id: string
  actionCode: string
  actionName: string
  position: string
  btnType: string
  icon: string
  actionType: string
  actionTarget: string
  confirmText: string
}

export interface RuntimeConfig {
  id: string
  listCode: string
  listName: string
  resType: string
  rowKey: string
  showSearch: boolean
  queryCols: number
  showIndex: boolean
  showSelection: boolean
  showPager: boolean
  pageSize: number
  pageSizes: number[]
  defaultSortField: string
  defaultSortOrder: string
  enableExport: boolean
  allowWrite: boolean
  showSummary: boolean
  operColWidth: number
  fixedOper: boolean
  columns: RuntimeColumn[]
  queryFields: RuntimeQueryField[]
  quickFilters: RuntimeFilterItem[]
  toolbarActions: RuntimeAction[]
  rowActions: RuntimeAction[]
}

export interface RuntimeQueryPayload {
  listCode: string
  pageNum: number
  pageSize: number
  queryParams?: Record<string, unknown>
  filterIds?: string[]
  sortField?: string
  sortOrder?: string
  extraParams?: Record<string, unknown>
}

export interface RuntimeDataResult extends PageResult<Record<string, unknown>> {
  summary?: Record<string, unknown>
}

export async function fetchLstabOptions(): Promise<LstabOption[]> {
  const { data } = await http.get<ApiResponse<LstabOption[]>>('/cmpt/lstab/options')
  return data.data
}

export async function fetchLstabPage(params: {
  listName?: string
  listCode?: string
  resId?: string
  pageNum?: number
  pageSize?: number
}): Promise<PageResult<LstabSummary>> {
  const { data } = await http.get<ApiResponse<PageResult<LstabSummary>>>('/cmpt/lstab/page', { params })
  return data.data
}

export async function fetchLstabDetail(id: string): Promise<LstabFullConfig> {
  const { data } = await http.get<ApiResponse<LstabFullConfig>>(`/cmpt/lstab/${id}`)
  return data.data
}

export async function saveLstabApi(payload: LstabFullConfig): Promise<LstabFullConfig> {
  const { data } = await http.post<ApiResponse<LstabFullConfig>>('/cmpt/lstab/save', payload)
  return data.data
}

export async function copyLstabApi(id: string): Promise<LstabFullConfig> {
  const { data } = await http.post<ApiResponse<LstabFullConfig>>(`/cmpt/lstab/${id}/copy`)
  return data.data
}

export async function deleteLstabApi(id: string): Promise<void> {
  await http.delete(`/cmpt/lstab/${id}`)
}

export async function simulateLstabRulesApi(id: string, userId: string): Promise<RuleSimulateResult> {
  const { data } = await http.post<ApiResponse<RuleSimulateResult>>(`/cmpt/lstab/${id}/rules/simulate`, {
    userId
  })
  return data.data
}

export async function fetchLstabRuntimeConfig(listCode: string): Promise<RuntimeConfig> {
  const { data } = await http.get<ApiResponse<RuntimeConfig>>(
    `/cmpt/lstab/runtime/config/${encodeURIComponent(listCode)}`
  )
  return data.data
}

export async function queryLstabRuntimeData(payload: RuntimeQueryPayload): Promise<RuntimeDataResult> {
  const { data } = await http.post<ApiResponse<RuntimeDataResult>>('/cmpt/lstab/runtime/data', payload)
  return data.data
}

export async function saveLstabRuntimeRowApi(payload: {
  listCode: string
  data: Record<string, unknown>
}): Promise<{ pkField: string; pkValue: unknown }> {
  const { data } = await http.post<ApiResponse<{ pkField: string; pkValue: unknown }>>(
    '/cmpt/lstab/runtime/save',
    payload
  )
  return data.data
}

export async function updateLstabRuntimeRowApi(payload: {
  listCode: string
  pkValue: unknown
  data: Record<string, unknown>
}): Promise<void> {
  await http.put('/cmpt/lstab/runtime/update', payload)
}

export async function deleteLstabRuntimeRowsApi(payload: {
  listCode: string
  pkValue?: unknown
  pkValues?: unknown[]
}): Promise<number> {
  const { data } = await http.post<ApiResponse<number>>('/cmpt/lstab/runtime/delete', payload)
  return data.data
}

export async function exportLstabRuntimeExcel(payload: RuntimeQueryPayload): Promise<void> {
  const res = await http.post('/cmpt/lstab/runtime/export', payload, {
    responseType: 'blob'
  })
  await saveExcelResponse(res, `${payload.listCode.replace(/:/g, '_')}.xlsx`)
}

/** @deprecated 已升级为导出 Excel（.xlsx），保留别名兼容旧调用 */
export const exportLstabRuntimeCsv = exportLstabRuntimeExcel
