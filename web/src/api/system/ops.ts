import { http } from '../http'
import { saveExcelResponse } from '@/utils/excel'

// ===== 审计日志 =====
export interface OperLogRecord {
  id: string
  module: string
  action: string
  method: string
  httpMethod: string
  requestUrl: string
  operUsername: string
  operRealName: string
  operOrgName: string
  operIp: string
  requestParams: string
  responseSummary: string
  status: number
  errorMsg: string
  costMs: number
  operTime: string
}

export interface LoginLogRecord {
  id: string
  username: string
  realName: string
  ipAddr: string
  browser: string
  os: string
  status: number
  message: string
  loginTime: string
}

export async function fetchOperLogPage(params: {
  module?: string
  operUsername?: string
  status?: number
  pageNum?: number
  pageSize?: number
}): Promise<{ total: number; records: OperLogRecord[] }> {
  const res = await http.get('/sys/log/oper/page', { params })
  return res.data.data
}

export async function deleteOperLogApi(id: string): Promise<void> {
  await http.delete(`/sys/log/oper/${id}`)
}

export async function cleanOperLogsApi(): Promise<void> {
  await http.delete('/sys/log/oper/clean')
}

export async function exportOperLogsExcel(params: {
  module?: string
  operUsername?: string
  status?: number
}): Promise<void> {
  const res = await http.get('/sys/log/oper/export', { params, responseType: 'blob' })
  await saveExcelResponse(res, '操作日志.xlsx')
}

export async function fetchLoginLogPage(params: {
  username?: string
  status?: number
  pageNum?: number
  pageSize?: number
}): Promise<{ total: number; records: LoginLogRecord[] }> {
  const res = await http.get('/sys/log/login/page', { params })
  return res.data.data
}

export async function deleteLoginLogApi(id: string): Promise<void> {
  await http.delete(`/sys/log/login/${id}`)
}

export async function cleanLoginLogsApi(): Promise<void> {
  await http.delete('/sys/log/login/clean')
}

export interface DailyActivityPoint {
  date: string
  label: string
  loginCount: number
  failLoginCount: number
  operCount: number
}

export interface ActivityTrendSummary {
  todayLogins: number
  todayFailedLogins: number
  todayOperations: number
  yesterdayLogins: number
  points: DailyActivityPoint[]
}

export async function fetchActivityTrend(days = 7): Promise<ActivityTrendSummary> {
  const res = await http.get('/sys/log/activity-trend', { params: { days } })
  return res.data.data
}

export async function exportLoginLogsExcel(params: { username?: string; status?: number }): Promise<void> {
  const res = await http.get('/sys/log/login/export', { params, responseType: 'blob' })
  await saveExcelResponse(res, '登录日志.xlsx')
}

// ===== 文件上传与头像 =====
export interface FileRecord {
  id: string
  originalName: string
  objectKey: string
  storageType: string
  contentType: string
  fileSize: number
  fileUrl: string
  category: string
  createBy: string
  createTime: string
}

export async function fetchFilePage(params: {
  originalName?: string
  category?: string
  pageNum?: number
  pageSize?: number
}): Promise<{ total: number; records: FileRecord[] }> {
  const res = await http.get('/sys/file/page', { params })
  return res.data.data
}

export async function uploadFileApi(file: File, category = 'general'): Promise<FileRecord> {
  const fd = new FormData()
  fd.append('file', file)
  const res = await http.post('/sys/file/upload', fd, {
    params: { category },
    headers: { 'Content-Type': 'multipart/form-data' }
  })
  return res.data.data
}

export async function uploadAvatarApi(file: File): Promise<FileRecord> {
  const fd = new FormData()
  fd.append('file', file)
  const res = await http.post('/sys/file/avatar', fd, {
    headers: { 'Content-Type': 'multipart/form-data' }
  })
  return res.data.data
}

export async function commonUploadFileApi(
  file: File,
  category = 'general',
  imagesOnly = false
): Promise<FileRecord> {
  const fd = new FormData()
  fd.append('file', file)
  const res = await http.post('/sys/file/common-upload', fd, {
    params: { category, imagesOnly },
    headers: { 'Content-Type': 'multipart/form-data' }
  })
  return res.data.data
}

export async function resolveFileMetaApi(urls: string[]): Promise<FileRecord[]> {
  const res = await http.post('/sys/file/resolve-meta', urls)
  return res.data.data
}

export async function deleteFileApi(id: string): Promise<void> {
  await http.delete(`/sys/file/${id}`)
}

// ===== 通知公告与站内信 =====
export interface NoticeRecord {
  id: string
  title: string
  noticeType: string
  content: string
  status: 'DRAFT' | 'PUBLISHED' | 'REVOKED' | string
  targetScope: 'ALL' | 'ORG' | 'USER' | string
  targetIds: string
  publishTime: string
  createBy: string
  createTime: string
}

export interface MyNoticeItem {
  id: string
  title: string
  noticeType: string
  content: string
  publishTime: string
  read: boolean
}

export interface MyNoticeInbox {
  unreadCount: number
  items: MyNoticeItem[]
}

export async function fetchNoticePage(params: {
  title?: string
  noticeType?: string
  status?: string
  pageNum?: number
  pageSize?: number
}): Promise<{ total: number; records: NoticeRecord[] }> {
  const res = await http.get('/sys/notice/page', { params })
  return res.data.data
}

export async function saveNoticeApi(
  payload: Partial<NoticeRecord> & { publishNow?: boolean }
): Promise<NoticeRecord> {
  const res = await http.post('/sys/notice/save', payload)
  return res.data.data
}

export async function updateNoticeApi(
  payload: Partial<NoticeRecord> & { publishNow?: boolean }
): Promise<NoticeRecord> {
  const res = await http.put('/sys/notice/update', payload)
  return res.data.data
}

export async function publishNoticeApi(id: string): Promise<void> {
  await http.post(`/sys/notice/${id}/publish`)
}

export async function revokeNoticeApi(id: string): Promise<void> {
  await http.post(`/sys/notice/${id}/revoke`)
}

export async function deleteNoticeApi(id: string): Promise<void> {
  await http.delete(`/sys/notice/${id}`)
}

export async function fetchMyNotices(limit = 20): Promise<MyNoticeInbox> {
  const res = await http.get('/sys/notice/my', { params: { limit } })
  return res.data.data
}

export async function markNoticeReadApi(id: string): Promise<void> {
  await http.post(`/sys/notice/${id}/read`)
}

export async function markAllNoticesReadApi(): Promise<void> {
  await http.post('/sys/notice/read-all')
}

// ===== 在线用户管理 =====
export interface OnlineUserRecord {
  sessionId: string
  maskedToken: string
  userId: string
  username: string
  realName: string
  orgName: string
  ipAddr: string
  browser: string
  os: string
  loginTime: string
  timeoutSeconds: number
  current: boolean
}

export async function fetchOnlineUserPage(params: {
  username?: string
  realName?: string
  ipAddr?: string
  pageNum?: number
  pageSize?: number
}): Promise<{ total: number; records: OnlineUserRecord[] }> {
  const res = await http.get('/sys/online/page', { params })
  return res.data.data
}

export async function forceLogoutSessionApi(sessionId: string): Promise<void> {
  await http.delete(`/sys/online/${encodeURIComponent(sessionId)}`)
}

export async function kickOnlineUserApi(userId: string): Promise<void> {
  await http.post(`/sys/online/kick-user/${encodeURIComponent(userId)}`)
}

// ===== 服务运行监控 =====
export interface ServerMonitorSnapshot {
  cpu: {
    processors: number
    systemUsage: number
    processUsage: number
    loadAverage: number
  }
  memory: {
    totalGb: number
    usedGb: number
    freeGb: number
    usagePercent: number
  }
  jvm: {
    heapUsedMb: number
    heapCommittedMb: number
    heapMaxMb: number
    heapUsagePercent: number
    nonHeapUsedMb: number
    nonHeapCommittedMb: number
    javaVersion: string
    vmName: string
    vmVendor: string
    startTime: string
    uptimeMs: number
    uptimeText: string
    threadCount: number
    daemonThreadCount: number
    peakThreadCount: number
    gcCount: number
    gcTimeMs: number
  }
  server: {
    hostName: string
    hostIp: string
    osName: string
    osVersion: string
    osArch: string
    workDir: string
    activeProfiles: string
    serverTime: string
    onlineSessionCount: number
  }
  pool: {
    poolName: string
    activeConnections: number
    idleConnections: number
    totalConnections: number
    threadsAwaiting: number
    maxPoolSize: number
    minIdle: number
    usagePercent: number
  }
  disks: {
    path: string
    totalGb: number
    usedGb: number
    freeGb: number
    usagePercent: number
  }[]
}

export async function fetchServerMonitor(): Promise<ServerMonitorSnapshot> {
  const res = await http.get('/sys/monitor/server')
  return res.data.data
}

// ===== 轻量定时任务 =====
export interface JobHandlerMeta {
  code: string
  name: string
  description: string
  defaultParam: string
}

export interface JobRecord {
  id: string
  jobName: string
  jobGroup: string
  handlerCode: string
  handlerName: string
  cronExpression: string
  jobParam: string
  concurrent: boolean
  enabled: boolean
  lastRunTime: string
  lastRunStatus: number | null
  nextRunTime: string
  remark: string
  createTime: string
}

export interface JobLogRecord {
  id: string
  jobId: string
  jobName: string
  handlerCode: string
  jobParam: string
  triggerType: string
  status: number
  costMs: number
  message: string
  errorDetail: string
  startTime: string
  endTime: string
}

export interface JobSavePayload {
  id?: string
  jobName: string
  jobGroup?: string
  handlerCode: string
  cronExpression: string
  jobParam?: string
  concurrent?: boolean
  enabled?: boolean
  remark?: string
}

export async function fetchJobHandlers(): Promise<JobHandlerMeta[]> {
  const res = await http.get('/sys/job/handlers')
  return res.data.data
}

export async function fetchJobPage(params: {
  jobName?: string
  jobGroup?: string
  enabled?: boolean
  pageNum?: number
  pageSize?: number
}): Promise<{ total: number; records: JobRecord[] }> {
  const res = await http.get('/sys/job/page', { params })
  return res.data.data
}

export async function saveJobApi(payload: JobSavePayload): Promise<JobRecord> {
  const res = await http.post('/sys/job/save', payload)
  return res.data.data
}

export async function updateJobApi(payload: JobSavePayload): Promise<JobRecord> {
  const res = await http.put('/sys/job/update', payload)
  return res.data.data
}

export async function toggleJobStatusApi(id: string, enabled: boolean): Promise<JobRecord> {
  const res = await http.put(`/sys/job/${id}/status`, { enabled })
  return res.data.data
}

export async function runJobOnceApi(id: string): Promise<JobLogRecord> {
  const res = await http.post(`/sys/job/${id}/run`)
  return res.data.data
}

export async function deleteJobApi(id: string): Promise<void> {
  await http.delete(`/sys/job/${id}`)
}

export async function fetchJobLogPage(params: {
  jobId?: string
  status?: number
  pageNum?: number
  pageSize?: number
}): Promise<{ total: number; records: JobLogRecord[] }> {
  const res = await http.get('/sys/job/log/page', { params })
  return res.data.data
}

export async function cleanJobLogsApi(jobId?: string): Promise<void> {
  await http.delete('/sys/job/log/clean', { params: jobId ? { jobId } : undefined })
}
