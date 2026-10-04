import { http } from '../http'

export interface LevelNamedItem {
  id: string
  name: string
}

export interface SupAlertLevelRecord {
  id: string
  levelCode: string
  levelName: string
  colorHex: string
  tagType: 'danger' | 'warning' | 'primary' | 'info' | 'success' | string
  sortNo: number
  defaultSilenceMinutes: number
  slaMinutes: number
  notifyInApp: boolean
  notifyWebhookUrl: string
  handlerRoleIds: string[]
  handlerUserIds: string[]
  handlerRoles: LevelNamedItem[]
  handlerUsers: LevelNamedItem[]
  routePath: string
  description: string
  builtin: boolean
  enabled: boolean
  openAlertCount: number
  overdueAlertCount: number
  ruleCount: number
  canHandle: boolean
  updateTime: string
}

export interface LevelCountItem {
  levelCode: string
  levelName: string
  colorHex: string
  tagType: string
  routePath: string
  slaMinutes: number
  openCount: number
  overdueCount: number
  todayCount: number
  canHandle: boolean
}

export interface SuperviseOverview {
  openAlerts: number
  criticalOpenAlerts: number
  todayEvents: number
  runningSources: number
  totalSources: number
  activeRules: number
  sseClients: number
  levelStats: LevelCountItem[]
}

export function formatSlaDuration(minutes?: number): string {
  const m = Number(minutes || 0)
  if (m <= 0) return '不限时'
  if (m < 60) return `${m} 分钟`
  const h = Math.floor(m / 60)
  const rem = m % 60
  if (h >= 24 && h % 24 === 0 && rem === 0) {
    return `${h / 24} 天（${h} 小时）`
  }
  return rem === 0 ? `${h} 小时` : `${h} 小时 ${rem} 分`
}

export function levelBadgeStyle(colorHex?: string) {
  const color = colorHex || '#2563eb'
  return {
    color,
    backgroundColor: `color-mix(in srgb, ${color} 11%, transparent)`,
    borderColor: `color-mix(in srgb, ${color} 30%, transparent)`
  }
}

export async function fetchSuperviseOverview(): Promise<SuperviseOverview> {
  const res = await http.get('/sup/overview')
  return res.data.data
}

export async function fetchAlertLevelList(): Promise<SupAlertLevelRecord[]> {
  const res = await http.get('/sup/level/list')
  return res.data.data
}

export async function fetchAlertLevelOptions(): Promise<SupAlertLevelRecord[]> {
  const res = await http.get('/sup/level/options')
  return res.data.data
}

export async function saveAlertLevelApi(payload: {
  levelCode: string
  levelName: string
  colorHex?: string
  tagType?: string
  sortNo?: number
  defaultSilenceMinutes?: number
  slaMinutes?: number
  notifyInApp?: boolean
  notifyWebhookUrl?: string
  handlerRoleIds?: string[]
  handlerUserIds?: string[]
  description?: string
  enabled?: boolean
}): Promise<SupAlertLevelRecord> {
  const res = await http.post('/sup/level/save', payload)
  return res.data.data
}

export async function updateAlertLevelApi(payload: {
  id: string
  levelCode: string
  levelName: string
  colorHex?: string
  tagType?: string
  sortNo?: number
  defaultSilenceMinutes?: number
  slaMinutes?: number
  notifyInApp?: boolean
  notifyWebhookUrl?: string
  handlerRoleIds?: string[]
  handlerUserIds?: string[]
  description?: string
  enabled?: boolean
}): Promise<SupAlertLevelRecord> {
  const res = await http.put('/sup/level/update', payload)
  return res.data.data
}

export async function toggleAlertLevelStatusApi(id: string, enabled: boolean): Promise<void> {
  await http.put(`/sup/level/${id}/status`, { enabled })
}

export async function deleteAlertLevelApi(id: string): Promise<void> {
  await http.delete(`/sup/level/${id}`)
}
