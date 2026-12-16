import { http } from '../http'
import type {
  FlowActionPayload,
  FlowStartPayload,
  FlowStartResult,
  FlowTrackView,
  InstanceDetailView,
  PreviewNextResult
} from './types'

export async function previewNextNodeApi(payload: {
  flowCode?: string
  instanceId?: string
  taskId?: string
  variables?: Record<string, unknown>
}): Promise<PreviewNextResult> {
  const res = await http.post('/flow/runtime/preview-next', payload)
  return res.data.data
}

export async function startFlowApi(payload: FlowStartPayload): Promise<FlowStartResult> {
  const res = await http.post('/flow/runtime/start', payload)
  return res.data.data
}

export async function executeFlowActionApi(payload: FlowActionPayload): Promise<InstanceDetailView> {
  const res = await http.post('/flow/runtime/action', payload)
  return res.data.data
}

export async function withdrawFlowApi(instanceId: string, comment = ''): Promise<InstanceDetailView> {
  const res = await http.post('/flow/runtime/withdraw', { instanceId, comment })
  return res.data.data
}

export async function cancelFlowApi(instanceId: string, comment = ''): Promise<InstanceDetailView> {
  const res = await http.post('/flow/runtime/cancel', { instanceId, comment })
  return res.data.data
}

export async function fetchFlowInstanceDetail(
  instanceId: string,
  taskId?: string
): Promise<InstanceDetailView> {
  const res = await http.get(`/flow/runtime/instance/${instanceId}`, { params: { taskId } })
  return res.data.data
}

export async function fetchFlowByBiz(bizType: string, bizKey: string): Promise<InstanceDetailView | null> {
  const res = await http.get('/flow/runtime/by-biz', { params: { bizType, bizKey } })
  return res.data.data
}

export async function fetchFlowTrack(instanceId: string): Promise<FlowTrackView> {
  const res = await http.get(`/flow/runtime/track/${instanceId}`)
  return res.data.data
}
