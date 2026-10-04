import { http } from '../http'

export interface SupRuleRecord {
  id: string
  ruleCode: string
  ruleName: string
  ruleType: 'CDC_CONDITION' | 'CDC_EXPR' | 'CDC_WINDOW' | 'SQL_SCHEDULE' | string
  sourceId: string
  sourceName: string
  dsId: string
  opTypes: string
  configJson: string
  severity: 'RED' | 'ORANGE' | 'YELLOW' | 'BLUE' | string
  severityName?: string
  severityColor?: string
  severityTagType?: string
  silenceMinutes: number
  messageTemplate: string
  notifyInApp: boolean
  notifyWebhookUrl: string
  cronExpression: string
  autoResolve: boolean
  resolveExpr: string
  enabled: boolean
  lastTriggerTime: string
  triggerCount: number
  remark: string
  createTime: string
}

export interface RuleEvalResult {
  matched: boolean
  hitTrace: string[]
  renderedTitle: string
  renderedSummary: string
  sqlSnapshotRows: Record<string, unknown>[]
}

export async function fetchSupRulePage(params: {
  ruleName?: string
  ruleType?: string
  severity?: string
  enabled?: boolean
  pageNum?: number
  pageSize?: number
}): Promise<{ total: number; records: SupRuleRecord[] }> {
  const res = await http.get('/sup/rule/page', { params })
  return res.data.data
}

export async function saveSupRuleApi(payload: {
  ruleCode: string
  ruleName: string
  ruleType: string
  sourceId?: string
  dsId?: string
  opTypes?: string
  configJson: string
  severity?: string
  silenceMinutes?: number
  messageTemplate?: string
  notifyInApp?: boolean
  notifyWebhookUrl?: string
  cronExpression?: string
  autoResolve?: boolean
  resolveExpr?: string
  enabled?: boolean
  remark?: string
}): Promise<SupRuleRecord> {
  const res = await http.post('/sup/rule/save', payload)
  return res.data.data
}

export async function updateSupRuleApi(payload: {
  id: string
  ruleCode: string
  ruleName: string
  ruleType: string
  sourceId?: string
  dsId?: string
  opTypes?: string
  configJson: string
  severity?: string
  silenceMinutes?: number
  messageTemplate?: string
  notifyInApp?: boolean
  notifyWebhookUrl?: string
  cronExpression?: string
  autoResolve?: boolean
  resolveExpr?: string
  enabled?: boolean
  remark?: string
}): Promise<SupRuleRecord> {
  const res = await http.put('/sup/rule/update', payload)
  return res.data.data
}

export async function toggleSupRuleStatusApi(id: string, enabled: boolean): Promise<void> {
  await http.put(`/sup/rule/${id}/status`, { enabled })
}

export async function runSqlRuleNowApi(id: string): Promise<RuleEvalResult> {
  const res = await http.post(`/sup/rule/${id}/run-sql`)
  return res.data.data
}

export async function simulateSupRuleApi(payload: {
  ruleType: string
  ruleName?: string
  opTypes?: string
  configJson: string
  severity?: string
  messageTemplate?: string
  dsId?: string
  sampleTable?: string
  sampleOp?: string
  samplePk?: string
  before?: Record<string, unknown>
  after?: Record<string, unknown>
}): Promise<RuleEvalResult> {
  const res = await http.post('/sup/rule/simulate', payload)
  return res.data.data
}

export async function deleteSupRuleApi(id: string): Promise<void> {
  await http.delete(`/sup/rule/${id}`)
}
