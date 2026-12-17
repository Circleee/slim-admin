import axios from 'axios'
import { ElMessage } from 'element-plus'
import { getSavedLocale } from '@/locales'

export const TOKEN_KEY = 'satoken'
const USER_CACHE_KEY = 'slim-admin-user'

export interface HttpError extends Error {
  code?: number
  status?: number
}

function createHttpError(message: string, code?: number, status?: number): HttpError {
  const err = new Error(message) as HttpError
  err.code = code
  err.status = status
  return err
}

let unauthorizedLock = false
let unauthorizedCleanup: (() => void) | null = null

export function registerUnauthorizedCleanup(handler: () => void): void {
  unauthorizedCleanup = handler
}

export const http = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '/api',
  timeout: 12000
})

function handleUnauthorized() {
  localStorage.removeItem(TOKEN_KEY)
  localStorage.removeItem(USER_CACHE_KEY)
  unauthorizedCleanup?.()
  if (!unauthorizedLock) {
    unauthorizedLock = true
    ElMessage.warning('登录状态已失效，请重新登录')
    if (!window.location.hash.includes('/login')) {
      window.location.hash = '#/login'
    }
    window.setTimeout(() => {
      unauthorizedLock = false
    }, 1500)
  }
  // 返回空消息 Error，确保业务层 finally 正常执行，同时避免 catch 再重复弹出错误提示
  return Promise.reject(createHttpError('', 401, 401))
}

http.interceptors.request.use((config) => {
  config.headers = config.headers || {}
  const token = localStorage.getItem(TOKEN_KEY)
  if (token) {
    config.headers[TOKEN_KEY] = token
  }
  config.headers['Accept-Language'] = getSavedLocale()
  return config
})

http.interceptors.response.use(
  (response) => {
    const body = response.data
    const isLoginReq = /\/(user|auth)\/login\b|\/user\/auth\//.test(response.config?.url || '')
    if (body && typeof body.code === 'number' && body.code !== 200) {
      if (body.code === 401 && !isLoginReq) {
        return handleUnauthorized()
      }
      return Promise.reject(createHttpError(body.message || '请求失败', body.code, response.status))
    }
    return response
  },
  async (error) => {
    const status = error?.response?.status
    const isLoginReq = /\/(user|auth)\/login\b|\/user\/auth\//.test(error?.config?.url || '')
    let payload = error?.response?.data
    if (payload instanceof Blob && payload.type?.includes('json')) {
      try {
        payload = JSON.parse(await payload.text())
      } catch {
        // ignore parse failure
      }
    }
    const code = payload?.code ?? status
    const msg = payload?.message || error?.message || '无法连接后端服务（请确认 :2929 已启动）'
    if ((status === 401 || code === 401) && !isLoginReq) {
      return handleUnauthorized()
    }
    return Promise.reject(createHttpError(msg, code, status))
  }
)
