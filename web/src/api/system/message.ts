import { http } from '../http'

export type MessageCategory = 'FLOW' | 'SUPERVISE' | 'NOTICE' | 'SYSTEM'
export type MessageLevel = 'INFO' | 'WARN' | 'URGENT'

export interface UserMessageRecord {
  id: string
  category: MessageCategory | string
  level: MessageLevel | string
  title: string
  content: string
  bizType: string
  bizId: string
  targetRoute: string
  senderName: string
  read: boolean
  readTime: string
  createTime: string
}

export interface MessageInboxSummary {
  unreadCount: number
  categoryUnread: Record<string, number>
  recentItems: UserMessageRecord[]
}

export interface NotifyChannelRecord {
  id: string
  channelCode: string
  channelName: string
  channelType: 'IN_APP' | 'WEBHOOK' | string
  webhookUrl: string
  hasSecret: boolean
  enabled: boolean
  isDefault: boolean
  builtin: boolean
  remark: string
  updateTime: string
}

export interface NotifyChannelSavePayload {
  id?: string
  channelCode: string
  channelName: string
  channelType: string
  webhookUrl?: string
  webhookSecret?: string
  clearSecret?: boolean
  enabled?: boolean
  isDefault?: boolean
  remark?: string
}

export interface NotifyChannelTestResult {
  success: boolean
  deliveredCount: number
  message: string
}

export interface NotifyLogRecord {
  id: string
  channelCode: string
  channelName: string
  channelType: string
  category: string
  title: string
  recipientCount: number
  recipientSummary: string
  bizType: string
  bizId: string
  status: 'SUCCESS' | 'FAILED' | string
  errorMsg: string
  costMs: number
  createTime: string
}

export async function fetchMyMessageSummary(limit = 15): Promise<MessageInboxSummary> {
  const res = await http.get('/sys/message/summary', { params: { limit } })
  return res.data.data
}

export async function fetchMyMessagePage(params: {
  category?: string
  readStatus?: string
  keyword?: string
  pageNum?: number
  pageSize?: number
}): Promise<{ total: number; records: UserMessageRecord[] }> {
  const res = await http.get('/sys/message/page', { params })
  return res.data.data
}

export async function markMessageReadApi(id: string): Promise<void> {
  await http.post(`/sys/message/${id}/read`)
}

export async function markMessageBatchReadApi(ids: string[]): Promise<void> {
  await http.post('/sys/message/read-batch', ids)
}

export async function markAllMessagesReadApi(category?: string): Promise<void> {
  await http.post('/sys/message/read-all', null, {
    params: category && category !== 'ALL' ? { category } : undefined
  })
}

export async function deleteMyMessageApi(id: string): Promise<void> {
  await http.delete(`/sys/message/${id}`)
}

export async function deleteMessageBatchApi(ids: string[]): Promise<void> {
  await http.post('/sys/message/delete-batch', ids)
}

export async function clearReadMessagesApi(): Promise<void> {
  await http.delete('/sys/message/clear-read')
}

export async function fetchNotifyChannelPage(params: {
  keyword?: string
  channelType?: string
  enabled?: boolean
  pageNum?: number
  pageSize?: number
}): Promise<{ total: number; records: NotifyChannelRecord[] }> {
  const res = await http.get('/sys/notify/channel/page', { params })
  return res.data.data
}

export async function saveNotifyChannelApi(payload: NotifyChannelSavePayload): Promise<NotifyChannelRecord> {
  const res = await http.post('/sys/notify/channel/save', payload)
  return res.data.data
}

export async function updateNotifyChannelApi(
  payload: NotifyChannelSavePayload
): Promise<NotifyChannelRecord> {
  const res = await http.put('/sys/notify/channel/update', payload)
  return res.data.data
}

export async function toggleNotifyChannelStatusApi(
  id: string,
  enabled: boolean
): Promise<NotifyChannelRecord> {
  const res = await http.put(`/sys/notify/channel/${id}/status`, { enabled })
  return res.data.data
}

export async function deleteNotifyChannelApi(id: string): Promise<void> {
  await http.delete(`/sys/notify/channel/${id}`)
}

export async function testNotifyChannelApi(
  id: string,
  payload?: { title?: string; content?: string }
): Promise<NotifyChannelTestResult> {
  const res = await http.post(`/sys/notify/channel/${id}/test`, payload || {})
  return res.data.data
}

export async function fetchNotifyLogPage(params: {
  keyword?: string
  channelCode?: string
  category?: string
  status?: string
  pageNum?: number
  pageSize?: number
}): Promise<{ total: number; records: NotifyLogRecord[] }> {
  const res = await http.get('/sys/notify/log/page', { params })
  return res.data.data
}

export async function deleteNotifyLogApi(id: string): Promise<void> {
  await http.delete(`/sys/notify/log/${id}`)
}

export async function cleanNotifyLogsApi(status?: string): Promise<void> {
  await http.delete('/sys/notify/log/clean', { params: status ? { status } : undefined })
}
