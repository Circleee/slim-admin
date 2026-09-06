import { http } from '../http'
import type { ApiResponse, PageResult } from './types'

export interface DatasourceRecord {
  id: string
  dsCode: string
  dsName: string
  dbType: string
  jdbcUrl: string
  schemaName: string
  username: string
  hasPassword: boolean
  isDefault: boolean
  disabled: boolean
  remark: string
  createTime: string
}

export interface DatasourceOption {
  id: string
  dsCode: string
  dsName: string
  dbType: string
  schemaName: string
  isDefault: boolean
}

export interface ConnectionTestResult {
  ok: boolean
  dbProduct: string
  dbVersion: string
  costMs: number
  message: string
}

export async function fetchDatasourcePage(params: {
  dsName?: string
  dbType?: string
  pageNum?: number
  pageSize?: number
}): Promise<PageResult<DatasourceRecord>> {
  const { data } = await http.get<ApiResponse<PageResult<DatasourceRecord>>>('/cmpt/datasource/page', {
    params
  })
  return data.data
}

export async function fetchDatasourceOptions(): Promise<DatasourceOption[]> {
  const { data } = await http.get<ApiResponse<DatasourceOption[]>>('/cmpt/datasource/options')
  return data.data
}

export async function saveDatasourceApi(payload: {
  dsCode: string
  dsName: string
  dbType: string
  jdbcUrl: string
  schemaName?: string
  username?: string
  password?: string
  disabled?: boolean
  remark?: string
}): Promise<DatasourceRecord> {
  const { data } = await http.post<ApiResponse<DatasourceRecord>>('/cmpt/datasource/save', payload)
  return data.data
}

export async function updateDatasourceApi(payload: {
  id: string
  dsCode: string
  dsName: string
  dbType: string
  jdbcUrl: string
  schemaName?: string
  username?: string
  password?: string
  disabled?: boolean
  remark?: string
}): Promise<DatasourceRecord> {
  const { data } = await http.put<ApiResponse<DatasourceRecord>>('/cmpt/datasource/update', payload)
  return data.data
}

export async function deleteDatasourceApi(id: string): Promise<void> {
  await http.delete(`/cmpt/datasource/${id}`)
}

export async function testDatasourceApi(payload: {
  id?: string
  dbType?: string
  jdbcUrl?: string
  username?: string
  password?: string
}): Promise<ConnectionTestResult> {
  const { data } = await http.post<ApiResponse<ConnectionTestResult>>('/cmpt/datasource/test', payload)
  return data.data
}
