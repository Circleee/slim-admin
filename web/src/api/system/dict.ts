import { http } from '../http'

export interface DictTypeRecord {
  id: string
  dictName: string
  dictType: string
  sourceType: 'STATIC' | 'TABLE' | string
  isTree: boolean
  dsId: string
  tableName: string
  valueCol: string
  labelCol: string
  parentCol: string
  sortCol: string
  filterDeleted: boolean
  disabled: boolean
  remark: string
  createTime: string
}

export interface DictDataRecord {
  id: string
  parentId: string
  dictType: string
  dictLabel: string
  dictValue: string
  tagType: string
  sortNo: number
  isDefault: boolean
  disabled: boolean
  remark: string
  createTime: string
}

export interface ConfigRecord {
  id: string
  configName: string
  configKey: string
  configValue: string
  isBuiltin: boolean
  remark: string
  createTime: string
}

export async function fetchDictTypePage(params: {
  dictName?: string
  dictType?: string
  pageNum?: number
  pageSize?: number
}): Promise<{ total: number; records: DictTypeRecord[] }> {
  const res = await http.get('/sys/dict/type/page', { params })
  return res.data.data
}

export async function saveDictTypeApi(payload: Partial<DictTypeRecord>): Promise<DictTypeRecord> {
  const res = await http.post('/sys/dict/type/save', payload)
  return res.data.data
}

export async function updateDictTypeApi(payload: Partial<DictTypeRecord>): Promise<DictTypeRecord> {
  const res = await http.put('/sys/dict/type/update', payload)
  return res.data.data
}

export async function deleteDictTypeApi(id: string): Promise<void> {
  await http.delete(`/sys/dict/type/${id}`)
}

export async function fetchDictDataList(dictType: string): Promise<DictDataRecord[]> {
  const res = await http.get('/sys/dict/data/list', { params: { dictType } })
  return res.data.data
}

export async function fetchDictByType(dictType: string): Promise<DictDataRecord[]> {
  const res = await http.get(`/sys/dict/data/by-type/${encodeURIComponent(dictType)}`)
  return res.data.data
}

export async function saveDictDataApi(payload: Partial<DictDataRecord>): Promise<DictDataRecord> {
  const res = await http.post('/sys/dict/data/save', payload)
  return res.data.data
}

export async function updateDictDataApi(payload: Partial<DictDataRecord>): Promise<DictDataRecord> {
  const res = await http.put('/sys/dict/data/update', payload)
  return res.data.data
}

export async function deleteDictDataApi(id: string): Promise<void> {
  await http.delete(`/sys/dict/data/${id}`)
}

export async function refreshDictCacheApi(): Promise<void> {
  await http.post('/sys/dict/refresh-cache')
}

export async function fetchDictTableColumnsApi(dsId: string, tableName: string): Promise<string[]> {
  const res = await http.get('/sys/dict/table-columns', { params: { dsId, tableName } })
  return res.data.data
}

export async function fetchConfigPage(params: {
  configName?: string
  configKey?: string
  pageNum?: number
  pageSize?: number
}): Promise<{ total: number; records: ConfigRecord[] }> {
  const res = await http.get('/sys/config/page', { params })
  return res.data.data
}

export async function fetchConfigValue(configKey: string): Promise<string> {
  const res = await http.get(`/sys/config/value/${encodeURIComponent(configKey)}`)
  return res.data.data
}

export async function saveConfigApi(payload: Partial<ConfigRecord>): Promise<ConfigRecord> {
  const res = await http.post('/sys/config/save', payload)
  return res.data.data
}

export async function updateConfigApi(payload: Partial<ConfigRecord>): Promise<ConfigRecord> {
  const res = await http.put('/sys/config/update', payload)
  return res.data.data
}

export async function deleteConfigApi(id: string): Promise<void> {
  await http.delete(`/sys/config/${id}`)
}

export async function refreshConfigCacheApi(): Promise<void> {
  await http.post('/sys/config/refresh-cache')
}
