import { http } from '../http'
import { saveExcelResponse, type ExcelImportResult } from '@/utils/excel'

export interface AreaNode {
  id: string
  code: string
  name: string
  orgCount: number
  children?: AreaNode[]
}

export interface OrgTreeNode {
  id: string
  parentId: string
  orgCode: string
  orgName: string
  children: OrgTreeNode[]
}

export interface OrgUserStat {
  orgId: string
  orgName: string
  userCount: number
  activeCount: number
}

export interface OrgRecord {
  id: string
  parentId?: string
  orgCode: string
  orgName: string
  areaCode: string
  areaName: string
  orgType?: string
  shortName?: string
  independent?: boolean
  formal: boolean
  disabled: boolean
  createTime: string
}

export interface OrgSavePayload {
  id?: string
  parentId?: string
  orgCode: string
  orgName: string
  areaCode: string
  areaName: string
  orgType?: string
  shortName?: string
  independent?: boolean
  formal?: boolean
  disabled?: boolean
  address?: string
}

export async function fetchOrgUserStats(limit = 10): Promise<OrgUserStat[]> {
  const res = await http.get('/sys/org/user-stats', { params: { limit } })
  return res.data.data
}

export async function fetchAreaTree(): Promise<AreaNode[]> {
  const res = await http.get('/sys/area/query-area-tree')
  return res.data.data
}

export async function fetchOrgTree(): Promise<OrgTreeNode[]> {
  const res = await http.get('/sys/org/tree')
  return res.data.data
}

export async function fetchOrgPage(params: {
  areaCode?: string
  orgCode?: string
  orgName?: string
  pageNum?: number
  pageSize?: number
}): Promise<{ total: number; records: OrgRecord[] }> {
  const res = await http.get('/sys/org/page', { params })
  return res.data.data
}

export async function saveOrgApi(payload: OrgSavePayload): Promise<OrgRecord> {
  const res = await http.post('/sys/org/save', payload)
  return res.data.data
}

export async function updateOrgApi(payload: OrgSavePayload): Promise<OrgRecord> {
  const res = await http.put('/sys/org/update', payload)
  return res.data.data
}

export async function deleteOrgApi(id: string): Promise<void> {
  await http.delete(`/sys/org/${id}`)
}

export async function exportOrgsExcel(params: {
  areaCode?: string
  orgCode?: string
  orgName?: string
}): Promise<void> {
  const res = await http.get('/sys/org/export', { params, responseType: 'blob' })
  await saveExcelResponse(res, '组织机构列表.xlsx')
}

export async function downloadOrgImportTemplate(): Promise<void> {
  const res = await http.get('/sys/org/import-template', { responseType: 'blob' })
  await saveExcelResponse(res, '机构导入模板.xlsx')
}

export async function importOrgsExcel(file: File, updateExisting: boolean): Promise<ExcelImportResult> {
  const fd = new FormData()
  fd.append('file', file)
  const res = await http.post('/sys/org/import', fd, {
    params: { updateExisting },
    headers: { 'Content-Type': 'multipart/form-data' },
    timeout: 60000
  })
  return res.data.data
}
