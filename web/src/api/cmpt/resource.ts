import { http } from '../http'
import type { ApiResponse, PageResult } from './types'

export interface ResourceRecord {
  id: string
  resCode: string
  resName: string
  resType: 'TABLE' | 'SQL'
  dsId: string
  dsName: string
  tableName: string
  isView: boolean
  sqlText: string
  pkField: string
  fieldCount: number
  remark: string
  createTime: string
}

export interface ResourceFieldRecord {
  id?: string
  resId?: string
  fieldName: string
  fieldLabel: string
  dataType: 'STRING' | 'NUMBER' | 'DATE' | 'DATETIME' | 'BOOLEAN' | string
  jdbcType: string
  fieldLength: number
  isPk: boolean
  defaultOp: string
  sortNo: number
}

export interface ResourceDetail {
  resource: ResourceRecord
  fields: ResourceFieldRecord[]
}

export interface DbTableItem {
  tableName: string
  tableType: string
  remarks: string
  imported: boolean
}

export interface SqlTestResult {
  columns: ResourceFieldRecord[]
  rows: Record<string, unknown>[]
  costMs: number
}

export interface SyncDiffPreview {
  added: ResourceFieldRecord[]
  updated: ResourceFieldRecord[]
  removed: ResourceFieldRecord[]
}

export async function fetchResourcePage(params: {
  resType?: 'TABLE' | 'SQL'
  dsId?: string
  resName?: string
  resCode?: string
  pageNum?: number
  pageSize?: number
}): Promise<PageResult<ResourceRecord>> {
  const { data } = await http.get<ApiResponse<PageResult<ResourceRecord>>>('/cmpt/resource/page', { params })
  return data.data
}

export async function fetchResourceOptions(resType?: 'TABLE' | 'SQL'): Promise<ResourceRecord[]> {
  const { data } = await http.get<ApiResponse<ResourceRecord[]>>('/cmpt/resource/options', {
    params: resType ? { resType } : undefined
  })
  return data.data
}

export async function fetchResourceDetail(id: string): Promise<ResourceDetail> {
  const { data } = await http.get<ApiResponse<ResourceDetail>>(`/cmpt/resource/${id}`)
  return data.data
}

export async function fetchDbTables(params: {
  dsId: string
  keyword?: string
  includeViews?: boolean
}): Promise<DbTableItem[]> {
  const { data } = await http.get<ApiResponse<DbTableItem[]>>('/cmpt/resource/db-tables', { params })
  return data.data
}

export async function importTableResourceApi(payload: {
  dsId: string
  tableName: string
  resCode?: string
  resName?: string
  isView?: boolean
  remark?: string
}): Promise<ResourceDetail> {
  const { data } = await http.post<ApiResponse<ResourceDetail>>('/cmpt/resource/import-table', payload)
  return data.data
}

export async function saveSqlResourceApi(payload: {
  id?: string
  resCode: string
  resName: string
  dsId: string
  sqlText: string
  pkField?: string
  remark?: string
  fields?: ResourceFieldRecord[]
}): Promise<ResourceDetail> {
  const { data } = await http.post<ApiResponse<ResourceDetail>>('/cmpt/resource/save-sql', payload)
  return data.data
}

export async function updateResourceApi(payload: {
  id: string
  resCode: string
  resName: string
  dsId?: string
  sqlText?: string
  pkField?: string
  remark?: string
}): Promise<ResourceRecord> {
  const { data } = await http.put<ApiResponse<ResourceRecord>>('/cmpt/resource/update', payload)
  return data.data
}

export async function deleteResourceApi(id: string): Promise<void> {
  await http.delete(`/cmpt/resource/${id}`)
}

export async function fetchResourceFields(id: string): Promise<ResourceFieldRecord[]> {
  const { data } = await http.get<ApiResponse<ResourceFieldRecord[]>>(`/cmpt/resource/${id}/fields`)
  return data.data
}

export async function saveResourceFieldsApi(
  id: string,
  fields: ResourceFieldRecord[]
): Promise<ResourceFieldRecord[]> {
  const { data } = await http.put<ApiResponse<ResourceFieldRecord[]>>(`/cmpt/resource/${id}/fields`, fields)
  return data.data
}

export async function previewSyncFieldsApi(id: string): Promise<SyncDiffPreview> {
  const { data } = await http.get<ApiResponse<SyncDiffPreview>>(`/cmpt/resource/${id}/sync-preview`)
  return data.data
}

export async function syncResourceFieldsApi(
  id: string,
  removeMissing = false
): Promise<ResourceFieldRecord[]> {
  const { data } = await http.post<ApiResponse<ResourceFieldRecord[]>>(
    `/cmpt/resource/${id}/sync-fields`,
    null,
    { params: { removeMissing } }
  )
  return data.data
}

export async function testSqlScriptApi(payload: {
  dsId: string
  sqlText: string
  extraParams?: Record<string, unknown>
}): Promise<SqlTestResult> {
  const { data } = await http.post<ApiResponse<SqlTestResult>>('/cmpt/resource/test-sql', payload)
  return data.data
}

export interface CodegenOptionsPayload {
  packageName?: string
  moduleName?: string
  className?: string
  businessName?: string
  routePath?: string
  permPrefix?: string
  author?: string
  queryFields?: string[]
  tableFields?: string[]
  formFields?: string[]
}

export interface CodegenGeneratedFile {
  fileName: string
  filePath: string
  language: string
  content: string
}

export interface CodegenPreviewResult {
  className: string
  tableName: string
  packageName: string
  moduleName: string
  businessName: string
  routePath: string
  permPrefix: string
  files: CodegenGeneratedFile[]
}

export async function previewCodegenApi(
  resourceId: string,
  options?: CodegenOptionsPayload
): Promise<CodegenPreviewResult> {
  const { data } = await http.post<ApiResponse<CodegenPreviewResult>>(
    `/cmpt/resource/${resourceId}/codegen/preview`,
    options || {}
  )
  return data.data
}

export async function downloadCodegenZipApi(
  resourceId: string,
  options?: CodegenOptionsPayload,
  fallbackName = 'slim-admin-codegen.zip'
): Promise<void> {
  const res = await http.post(`/cmpt/resource/${resourceId}/codegen/zip`, options || {}, {
    responseType: 'blob'
  })
  const disposition = String(res.headers?.['content-disposition'] || '')
  const match = disposition.match(/filename\*?=(?:UTF-8'')?["']?([^"';\n]+)/i)
  const filename = match ? decodeURIComponent(match[1].trim()) : fallbackName
  const blob = new Blob([res.data], { type: 'application/zip' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = filename
  document.body.appendChild(a)
  a.click()
  a.remove()
  URL.revokeObjectURL(url)
}
