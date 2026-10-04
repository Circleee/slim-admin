import { http } from '../http'

export interface CdcSourceRecord {
  id: string
  sourceCode: string
  sourceName: string
  dsId: string
  dbType: string
  schemaName: string
  tableName: string
  pkColumn: string
  captureMode: 'DEBEZIUM_WAL' | 'DEBEZIUM_MYSQL' | 'PG_TRIGGER' | 'SNAPSHOT_POLLING' | 'WEBHOOK' | string
  pollIntervalSec: number
  webhookSecret: string
  enabled: boolean
  runStatus: 'RUNNING' | 'STOPPED' | 'ERROR' | string
  lastError: string
  lastEventTime: string
  totalEvents: number
  remark: string
  createTime: string
}

export interface CdcDiagnosticCheck {
  name: string
  passed: boolean
  detail: string
}

export interface CdcDiagnosticResult {
  ready: boolean
  captureMode: string
  dbProduct: string
  dbVersion: string
  summary: string
  items: CdcDiagnosticCheck[]
  suggestion: string
}

export interface CdcEventRecord {
  id: string
  sourceId: string
  sourceCode: string
  tableName: string
  captureMode: string
  opType: 'INSERT' | 'UPDATE' | 'DELETE' | string
  pkValue: string
  beforeJson: string
  afterJson: string
  changedFields: string
  diffJson: string
  matchedRuleCount: number
  eventTime: string
}

export async function fetchCdcSourcePage(params: {
  sourceName?: string
  captureMode?: string
  pageNum?: number
  pageSize?: number
}): Promise<{ total: number; records: CdcSourceRecord[] }> {
  const res = await http.get('/sup/cdc/page', { params })
  return res.data.data
}

export async function fetchCdcSourceOptions(): Promise<CdcSourceRecord[]> {
  const res = await http.get('/sup/cdc/options')
  return res.data.data
}

export async function saveCdcSourceApi(payload: {
  sourceCode: string
  sourceName: string
  dsId?: string
  dbType?: string
  schemaName?: string
  tableName: string
  pkColumn?: string
  captureMode: string
  pollIntervalSec?: number
  webhookSecret?: string
  enabled?: boolean
  remark?: string
}): Promise<CdcSourceRecord> {
  const res = await http.post('/sup/cdc/save', payload)
  return res.data.data
}

export async function updateCdcSourceApi(payload: {
  id: string
  sourceCode: string
  sourceName: string
  dsId?: string
  dbType?: string
  schemaName?: string
  tableName: string
  pkColumn?: string
  captureMode: string
  pollIntervalSec?: number
  webhookSecret?: string
  enabled?: boolean
  remark?: string
}): Promise<CdcSourceRecord> {
  const res = await http.put('/sup/cdc/update', payload)
  return res.data.data
}

export async function toggleCdcSourceStatusApi(id: string, enabled: boolean): Promise<CdcSourceRecord> {
  const res = await http.put(`/sup/cdc/${id}/status`, { enabled })
  return res.data.data
}

export async function diagnoseCdcSourceApi(id: string): Promise<CdcDiagnosticResult> {
  const res = await http.post(`/sup/cdc/${id}/diagnose`)
  return res.data.data
}

export async function pollCdcSourceNowApi(id: string): Promise<void> {
  await http.post(`/sup/cdc/${id}/poll-now`)
}

export async function deleteCdcSourceApi(id: string): Promise<void> {
  await http.delete(`/sup/cdc/${id}`)
}

export async function fetchCdcEventPage(params: {
  sourceId?: string
  opType?: string
  pkValue?: string
  pageNum?: number
  pageSize?: number
}): Promise<{ total: number; records: CdcEventRecord[] }> {
  const res = await http.get('/sup/cdc/events/page', { params })
  return res.data.data
}

export async function cleanCdcEventsApi(sourceId?: string): Promise<void> {
  await http.delete('/sup/cdc/events/clean', { params: sourceId ? { sourceId } : {} })
}
