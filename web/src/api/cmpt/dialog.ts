import { http } from '../http'
import type { ApiResponse, PageResult } from './types'

export interface DialogSummary {
  id: string
  dialogCode: string
  dialogName: string
  resId: string
  resName: string
  resType: string
  selectionMode: 'SINGLE' | 'MULTIPLE' | string
  valueField: string
  labelField: string
  dialogWidth: string
  pageSize: number
  disabled: boolean
  remark: string
  createTime: string
}

export interface DialogColumnItem {
  fieldName: string
  label: string
  width?: string
  minWidth?: string
  dictType?: string
}

export interface DialogSearchItem {
  fieldName: string
  label: string
  queryOp: 'LIKE' | 'EQ' | string
  controlType: 'INPUT' | 'DICT_SELECT' | string
  dictType?: string
  placeholder?: string
}

export interface DialogFullConfig {
  id?: string
  dialogCode: string
  dialogName: string
  resId: string
  selectionMode: 'SINGLE' | 'MULTIPLE' | string
  valueField: string
  labelField: string
  returnFields: string[]
  displayColumns: DialogColumnItem[]
  searchFields: DialogSearchItem[]
  dialogWidth: string
  pageSize: number
  disabled: boolean
  remark: string
}

export async function fetchDialogPage(params: {
  dialogName?: string
  dialogCode?: string
  selectionMode?: string
  pageNum?: number
  pageSize?: number
}): Promise<PageResult<DialogSummary>> {
  const { data } = await http.get<ApiResponse<PageResult<DialogSummary>>>('/cmpt/dialog/page', { params })
  return data.data
}

export async function fetchDialogDetail(id: string): Promise<DialogFullConfig> {
  const { data } = await http.get<ApiResponse<DialogFullConfig>>(`/cmpt/dialog/${id}`)
  return data.data
}

export async function saveDialogApi(payload: DialogFullConfig): Promise<DialogFullConfig> {
  const { data } = await http.post<ApiResponse<DialogFullConfig>>('/cmpt/dialog/save', payload)
  return data.data
}

export async function deleteDialogApi(id: string): Promise<void> {
  await http.delete(`/cmpt/dialog/${id}`)
}

export async function fetchDialogRuntimeConfig(dialogCode: string): Promise<DialogFullConfig> {
  const { data } = await http.get<ApiResponse<DialogFullConfig>>(
    `/cmpt/dialog/runtime/config/${encodeURIComponent(dialogCode)}`
  )
  return data.data
}

export async function queryDialogRuntimeData(payload: {
  dialogCode: string
  pageNum: number
  pageSize: number
  queryParams?: Record<string, unknown>
  extraParams?: Record<string, unknown>
}): Promise<PageResult<Record<string, unknown>>> {
  const { data } = await http.post<ApiResponse<PageResult<Record<string, unknown>>>>(
    '/cmpt/dialog/runtime/data',
    payload
  )
  return data.data
}

export async function resolveDialogLabelsApi(
  dialogCode: string,
  values: string[]
): Promise<Record<string, string>> {
  const { data } = await http.post<ApiResponse<Record<string, string>>>(
    '/cmpt/dialog/runtime/resolve-labels',
    {
      dialogCode,
      values
    }
  )
  return data.data
}
