import { http } from '../http'

export interface LoginResult {
  token: string
  tokenName: string
  userId: string
  username: string
  realName: string
  employeeNo?: string
  avatar?: string
  orgCode?: string
  orgName?: string
}

export interface UserInfo {
  userId: string
  username: string
  realName: string
  employeeNo?: string
  avatar?: string
  phone?: string
  email?: string
  gender?: string
  remark?: string
  orgId?: string
  orgCode?: string
  orgName?: string
  roles?: string[]
  permissions?: string[]
}

export async function loginApi(username: string, password: string): Promise<LoginResult> {
  const res = await http.post('/user/login', { username, password })
  return res.data.data
}

export async function fetchUserInfoApi(): Promise<UserInfo> {
  const res = await http.get('/user/info')
  return res.data.data
}

export async function logoutApi(): Promise<void> {
  await http.post('/user/logout')
}

export async function updateProfileApi(payload: {
  realName: string
  phone?: string
  email?: string
  gender?: string
  remark?: string
}): Promise<void> {
  await http.put('/user/profile', payload)
}

export interface ExternalAuthProviderMeta {
  code: string
  name: string
  icon: string
  hasAuthorizeUrl: boolean
}

export async function fetchExternalAuthProvidersApi(): Promise<ExternalAuthProviderMeta[]> {
  const res = await http.get('/user/auth/providers')
  return res.data.data || []
}

export async function fetchExternalAuthorizeUrlApi(provider: string, redirectUri = ''): Promise<string> {
  const res = await http.get(`/user/auth/authorize/${encodeURIComponent(provider)}`, {
    params: { redirectUri }
  })
  return res.data.data?.authorizeUrl || ''
}

export async function externalLoginApi(
  provider: string,
  payload: {
    code?: string
    ticket?: string
    username?: string
    password?: string
    state?: string
    redirectUri?: string
    extra?: Record<string, string>
  }
): Promise<LoginResult> {
  const res = await http.post(`/user/auth/external/${encodeURIComponent(provider)}`, payload)
  return res.data.data
}

export async function changePasswordApi(oldPassword: string, newPassword: string): Promise<void> {
  await http.put('/user/password', { oldPassword, newPassword })
}
