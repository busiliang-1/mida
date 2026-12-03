import axios from 'axios'
import { getToken } from '@/utils/auth'

const TENANT_ID = import.meta.env.VITE_TENANT_ID || '1'
const INTERNAL_TOKEN = import.meta.env.VITE_INTERNAL_TOKEN || ''

/** yudao 的「未登录/令牌过期」业务码，和 HTTP 401 都要按登出处理 */
const UNAUTHORIZED_CODES = [401, 1002]

function normalizeBusinessError(body, response) {
  const error = new Error(body?.msg || `请求失败（${body?.code ?? response?.status ?? 'unknown'}）`)
  error.code = body?.code
  error.status = response?.status
  error.data = body?.data
  return error
}

function normalizeHttpError(error) {
  const status = error?.response?.status
  const body = error?.response?.data
  const result = new Error(body?.msg || error?.message || '网络请求失败')
  result.status = status
  result.code = body?.code
  return result
}

function attachResponseHandler(instance) {
  instance.interceptors.response.use(
    (response) => {
      window.dispatchEvent(new CustomEvent('mida-admin-backend-ok'))
      const body = response.data
      if (body && typeof body.code === 'number' && body.code !== 0) {
        const error = normalizeBusinessError(body, response)
        if (UNAUTHORIZED_CODES.includes(error.code)) {
          window.dispatchEvent(new CustomEvent('mida-admin-unauthorized', { detail: error }))
        }
        return Promise.reject(error)
      }
      return body?.data
    },
    (error) => {
      const normalized = normalizeHttpError(error)
      if (!error?.response) {
        window.dispatchEvent(new CustomEvent('mida-admin-backend-down'))
      }
      if (UNAUTHORIZED_CODES.includes(normalized.status) || UNAUTHORIZED_CODES.includes(normalized.code)) {
        window.dispatchEvent(new CustomEvent('mida-admin-unauthorized', { detail: normalized }))
      }
      return Promise.reject(normalized)
    }
  )
}

function attachAuthHeader(instance) {
  instance.interceptors.request.use((config) => {
    const token = getToken()
    if (token) config.headers.Authorization = `Bearer ${token}`
    config.headers['tenant-id'] = TENANT_ID
    return config
  })
}

/** 芋道标准后台接口：/admin-api/** */
export const adminHttp = axios.create({
  baseURL: import.meta.env.VITE_ADMIN_API || '/admin-api',
  timeout: 15000
})

/**
 * mate 模块的 v1 管理端接口挂在 /api/v1/admin/**（不带 admin-api 前缀），
 * 认证审核、风控举报、黑名单都走这个实例。
 */
export const v1Http = axios.create({
  baseURL: import.meta.env.VITE_V1_API || '/api/v1',
  timeout: 15000
})

export const internalHttp = axios.create({
  baseURL: import.meta.env.VITE_INTERNAL_API || '/api',
  timeout: 15000
})

attachAuthHeader(adminHttp)
attachAuthHeader(v1Http)

internalHttp.interceptors.request.use((config) => {
  if (INTERNAL_TOKEN) config.headers['X-Internal-Token'] = INTERNAL_TOKEN
  return config
})

attachResponseHandler(adminHttp)
attachResponseHandler(v1Http)
attachResponseHandler(internalHttp)
