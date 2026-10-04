import { http } from '../http'
import { saveExcelResponse } from '@/utils/excel'

export interface SupAlertRecord {
  id: string
  ruleId: string
  ruleCode: string
  ruleName: string
  sourceCode: string
  tableName: string
  eventId: string
  opType: string
  pkValue: string
  severity: 'RED' | 'ORANGE' | 'YELLOW' | 'BLUE' | string
  severityName?: string
  severityColor?: string
  severityTagType?: string
  slaMinutes?: number
  deadlineTime?: string
  overdue?: boolean
  canHandle?: boolean
  handlerScopeSummary?: string
  title: string
  summary: string
  beforeJson: string
  afterJson: string
  diffJson: string
  hitTraceJson: string
  status: 'OPEN' | 'PROCESSING' | 'RESOLVED' | 'IGNORED' | string
  handlerName: string
  handleNote: string
  handleTime: string
  createTime: string
}

export interface SupWhitelistRecord {
  id: string
  ruleId: string
  ruleName: string
  pkValue: string
  reason: string
  expireTime: string
  createBy: string
  createTime: string
}

export async function fetchSupAlertPage(params: {
  keyword?: string
  severity?: string
  status?: string
  onlyMine?: boolean
  pageNum?: number
  pageSize?: number
}): Promise<{ total: number; records: SupAlertRecord[] }> {
  const res = await http.get('/sup/alert/page', { params })
  return res.data.data
}

export async function exportSupAlertsExcel(params: {
  keyword?: string
  severity?: string
  status?: string
  onlyMine?: boolean
}): Promise<void> {
  const res = await http.get('/sup/alert/export', { params, responseType: 'blob' })
  await saveExcelResponse(res, '数据监督预警台账.xlsx')
}

export async function handleSupAlertApi(
  id: string,
  payload: { status: string; handleNote?: string }
): Promise<SupAlertRecord> {
  const res = await http.put(`/sup/alert/${id}/handle`, payload)
  return res.data.data
}

export async function addAlertWhitelistApi(
  id: string,
  payload?: { reason?: string; expireDays?: number }
): Promise<void> {
  await http.post(`/sup/alert/${id}/whitelist`, payload || {})
}

export async function fetchSupWhitelist(): Promise<SupWhitelistRecord[]> {
  const res = await http.get('/sup/whitelist/list')
  return res.data.data
}

export async function removeSupWhitelistApi(id: string): Promise<void> {
  await http.delete(`/sup/whitelist/${id}`)
}
