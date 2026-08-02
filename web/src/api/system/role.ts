import { http } from '../http'

export interface RoleRecord {
  id: string
  roleCode: string
  roleName: string
  dataScope: string
  sortNo: number
  disabled: boolean
  remark: string
  userCount?: number
  createTime: string
}

export interface RoleMemberRecord {
  id: string
  username: string
  realName: string
  orgId: string
  orgName: string
  phone: string
  disabled: boolean
  createTime: string
}

export interface RoleSavePayload {
  id?: string
  roleCode: string
  roleName: string
  dataScope?: string
  sortNo?: number
  disabled?: boolean
  remark?: string
}

export interface DataScopeConfig {
  dataScope: string
  orgIds: string[]
}

export async function fetchRoleList(): Promise<RoleRecord[]> {
  const res = await http.get('/sys/role/list')
  return res.data.data
}

export async function fetchRolePage(params: {
  roleCode?: string
  roleName?: string
  pageNum?: number
  pageSize?: number
}): Promise<{ total: number; records: RoleRecord[] }> {
  const res = await http.get('/sys/role/page', { params })
  return res.data.data
}

export async function saveRoleApi(payload: RoleSavePayload): Promise<RoleRecord> {
  const res = await http.post('/sys/role/save', payload)
  return res.data.data
}

export async function updateRoleApi(payload: RoleSavePayload): Promise<RoleRecord> {
  const res = await http.put('/sys/role/update', payload)
  return res.data.data
}

export async function deleteRoleApi(id: string): Promise<void> {
  await http.delete(`/sys/role/${id}`)
}

export async function fetchRoleMenuIds(roleId: string): Promise<string[]> {
  const res = await http.get(`/sys/role/${roleId}/menus`)
  return res.data.data
}

export async function assignRoleMenusApi(roleId: string, menuIds: string[]): Promise<void> {
  await http.put(`/sys/role/${roleId}/menus`, { menuIds })
}

export async function fetchRoleDataScope(roleId: string): Promise<DataScopeConfig> {
  const res = await http.get(`/sys/role/${roleId}/data-scope`)
  return res.data.data
}

export async function assignRoleDataScopeApi(roleId: string, payload: DataScopeConfig): Promise<void> {
  await http.put(`/sys/role/${roleId}/data-scope`, payload)
}

export async function fetchRoleAssignedUsers(
  roleId: string,
  params: { username?: string; realName?: string; orgId?: string; pageNum?: number; pageSize?: number }
): Promise<{ total: number; records: RoleMemberRecord[] }> {
  const res = await http.get(`/sys/role/${roleId}/users/page`, { params })
  return res.data.data
}

export async function fetchRoleUnassignedUsers(
  roleId: string,
  params: { username?: string; realName?: string; orgId?: string; pageNum?: number; pageSize?: number }
): Promise<{ total: number; records: RoleMemberRecord[] }> {
  const res = await http.get(`/sys/role/${roleId}/users/unassigned`, { params })
  return res.data.data
}

export async function grantRoleUsersApi(
  roleId: string,
  userIds: string[]
): Promise<{ count: number; message: string }> {
  const res = await http.post(`/sys/role/${roleId}/users/grant`, { userIds })
  return { count: res.data.data, message: res.data.message }
}

export async function grantRoleUsersByOrgApi(
  roleId: string,
  orgId: string,
  includeChildren: boolean
): Promise<{ count: number; message: string }> {
  const res = await http.post(`/sys/role/${roleId}/users/grant-by-org`, { orgId, includeChildren })
  return { count: res.data.data, message: res.data.message }
}

export async function revokeRoleUsersApi(
  roleId: string,
  userIds: string[]
): Promise<{ count: number; message: string }> {
  const res = await http.post(`/sys/role/${roleId}/users/revoke`, { userIds })
  return { count: res.data.data, message: res.data.message }
}
