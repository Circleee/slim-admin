import { http } from '../http'
import { saveExcelResponse, type ExcelImportResult } from '@/utils/excel'

export interface UserRecord {
  id: string
  username: string
  realName: string
  employeeNo: string
  avatar: string
  phone: string
  email: string
  orgId: string
  orgCode: string
  orgName: string
  gender: string
  disabled: boolean
  remark: string
  roleIds: string[]
  roleNames: string[]
  postIds?: string[]
  postNames?: string[]
  createTime: string
}

export interface UserSavePayload {
  id?: string
  username: string
  realName: string
  password?: string
  employeeNo?: string
  phone?: string
  email?: string
  orgId?: string
  gender?: string
  disabled?: boolean
  remark?: string
  roleIds?: string[]
  postIds?: string[]
}

export async function fetchUserPage(params: {
  username?: string
  realName?: string
  orgId?: string
  disabled?: boolean
  pageNum?: number
  pageSize?: number
}): Promise<{ total: number; records: UserRecord[] }> {
  const res = await http.get('/sys/user/page', { params })
  return res.data.data
}

export async function saveUserApi(payload: UserSavePayload): Promise<string> {
  const res = await http.post('/sys/user/save', payload)
  return res.data.data
}

export async function updateUserApi(payload: UserSavePayload): Promise<void> {
  await http.put('/sys/user/update', payload)
}

export async function deleteUserApi(id: string): Promise<void> {
  await http.delete(`/sys/user/${id}`)
}

export async function resetUserPasswordApi(id: string, password = '1'): Promise<void> {
  await http.post(`/sys/user/${id}/reset-password`, null, { params: { password } })
}

export async function assignUserRolesApi(id: string, roleIds: string[]): Promise<void> {
  await http.put(`/sys/user/${id}/roles`, { roleIds })
}

export async function batchAssignUserRolesApi(payload: {
  userIds: string[]
  roleIds: string[]
  mode: 'APPEND' | 'REPLACE' | 'REMOVE'
}): Promise<{ count: number; message: string }> {
  const res = await http.post('/sys/user/batch-assign-roles', payload)
  return { count: res.data.data, message: res.data.message }
}

export async function exportUsersExcel(params: {
  username?: string
  realName?: string
  orgId?: string
  disabled?: boolean
}): Promise<void> {
  const res = await http.get('/sys/user/export', { params, responseType: 'blob' })
  await saveExcelResponse(res, '用户列表.xlsx')
}

export async function downloadUserImportTemplate(): Promise<void> {
  const res = await http.get('/sys/user/import-template', { responseType: 'blob' })
  await saveExcelResponse(res, '用户导入模板.xlsx')
}

export async function importUsersExcel(file: File, updateExisting: boolean): Promise<ExcelImportResult> {
  const fd = new FormData()
  fd.append('file', file)
  const res = await http.post('/sys/user/import', fd, {
    params: { updateExisting },
    headers: { 'Content-Type': 'multipart/form-data' },
    timeout: 60000
  })
  return res.data.data
}
