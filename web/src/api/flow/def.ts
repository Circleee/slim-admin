import { http } from '../http'
import type {
  FlowCategoryRecord,
  FlowDefDetail,
  FlowDefSavePayload,
  FlowDefSummary,
  FlowTreeNode,
  FlowValidationError
} from './types'

export async function fetchFlowCategories(includeDisabled = false): Promise<FlowCategoryRecord[]> {
  const res = await http.get('/flow/category/list', { params: { includeDisabled } })
  return res.data.data
}

export async function saveFlowCategoryApi(payload: Partial<FlowCategoryRecord>): Promise<FlowCategoryRecord> {
  const res = await http.post('/flow/category/save', payload)
  return res.data.data
}

export async function updateFlowCategoryApi(
  payload: Partial<FlowCategoryRecord>
): Promise<FlowCategoryRecord> {
  const res = await http.put('/flow/category/update', payload)
  return res.data.data
}

export async function deleteFlowCategoryApi(id: string): Promise<void> {
  await http.delete(`/flow/category/${id}`)
}

export async function fetchFlowDefPage(params: {
  flowName?: string
  flowCode?: string
  catId?: string
  isPublish?: number
  pageNum?: number
  pageSize?: number
}): Promise<{ total: number; records: FlowDefSummary[] }> {
  const res = await http.get('/flow/def/page', { params })
  return res.data.data
}

export async function fetchFlowDefDetail(defId: string): Promise<FlowDefDetail> {
  const res = await http.get(`/flow/def/${defId}`)
  return res.data.data
}

export async function saveFlowDefApi(payload: FlowDefSavePayload): Promise<FlowDefDetail> {
  const res = await http.post('/flow/def/save', payload)
  return res.data.data
}

export async function validateFlowTreeApi(uiTree: FlowTreeNode): Promise<FlowValidationError[]> {
  const res = await http.post('/flow/def/validate', uiTree)
  return res.data.data
}

export async function publishFlowDefApi(defId: string): Promise<FlowDefDetail> {
  const res = await http.post(`/flow/def/${defId}/publish`)
  return res.data.data
}

export async function copyFlowDefApi(defId: string): Promise<FlowDefDetail> {
  const res = await http.post(`/flow/def/${defId}/copy`)
  return res.data.data
}

export async function toggleFlowDefStatusApi(defId: string, active: boolean): Promise<void> {
  await http.put(`/flow/def/${defId}/status`, { active })
}

export async function deleteFlowDefApi(defId: string): Promise<void> {
  await http.delete(`/flow/def/${defId}`)
}

export async function fetchFlowVersions(flowCode: string): Promise<FlowDefSummary[]> {
  const res = await http.get(`/flow/def/versions/${encodeURIComponent(flowCode)}`)
  return res.data.data
}
