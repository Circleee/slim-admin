import { http } from '../http'
import type { FlowCenterItem, StartableFlowItem } from './types'

export async function fetchStartableFlows(): Promise<StartableFlowItem[]> {
  const res = await http.get('/flow/center/startable')
  return res.data.data
}

export async function fetchFlowTodoPage(params: {
  title?: string
  flowCode?: string
  pageNum?: number
  pageSize?: number
}): Promise<{ total: number; records: FlowCenterItem[] }> {
  const res = await http.get('/flow/center/todo', { params })
  return res.data.data
}

export async function fetchFlowDonePage(params: {
  title?: string
  flowCode?: string
  pageNum?: number
  pageSize?: number
}): Promise<{ total: number; records: FlowCenterItem[] }> {
  const res = await http.get('/flow/center/done', { params })
  return res.data.data
}

export async function fetchFlowStartedPage(params: {
  title?: string
  flowCode?: string
  bizStatus?: string
  pageNum?: number
  pageSize?: number
}): Promise<{ total: number; records: FlowCenterItem[] }> {
  const res = await http.get('/flow/center/started', { params })
  return res.data.data
}

export async function fetchFlowCcPage(params: {
  title?: string
  isRead?: boolean
  pageNum?: number
  pageSize?: number
}): Promise<{ total: number; records: FlowCenterItem[] }> {
  const res = await http.get('/flow/center/cc', { params })
  return res.data.data
}

export async function markFlowCcReadApi(ccId: string): Promise<void> {
  await http.post(`/flow/center/cc/${ccId}/read`)
}

export async function fetchFlowBadge(): Promise<{ todoCount: number; unreadCcCount: number }> {
  const res = await http.get('/flow/center/badge')
  return res.data.data
}

export async function fetchAdminInstancePage(params: {
  title?: string
  flowCode?: string
  bizStatus?: string
  starterName?: string
  pageNum?: number
  pageSize?: number
}): Promise<{ total: number; records: FlowCenterItem[] }> {
  const res = await http.get('/flow/admin/instance/page', { params })
  return res.data.data
}

export async function adminReassignTaskApi(taskId: string, userIds: string[], reason = ''): Promise<void> {
  await http.put(`/flow/admin/task/${taskId}/reassign`, { userIds, reason })
}

export async function adminTerminateInstanceApi(instanceId: string, reason = ''): Promise<void> {
  await http.post(`/flow/admin/instance/${instanceId}/terminate`, { reason })
}
