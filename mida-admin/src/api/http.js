import axios from 'axios'
import { getToken } from '@/utils/auth'

const TENANT_ID = import.meta.env.VITE_TENANT_ID || '1'
const INTERNAL_TOKEN = import.meta.env.VITE_INTERNAL_TOKEN || ''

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
      const body = response.data
      if (body && typeof body.code === 'number' && body.code !== 0) {
        const error = normalizeBusinessError(body, response)
        if (error.code === 401) {
          window.dispatchEvent(new CustomEvent('mida-admin-unauthorized', { detail: error }))
        }
        return Promise.reject(error)
      }
      return body?.data
    },
    (error) => {
      const normalized = normalizeHttpError(error)
      if (normalized.status === 401 || normalized.code === 401) {
        window.dispatchEvent(new CustomEvent('mida-admin-unauthorized', { detail: normalized }))
      }
      return Promise.reject(normalized)
    }
  )
}

export const adminHttp = axios.create({
  baseURL: import.meta.env.VITE_ADMIN_API || '/admin-api',
  timeout: 15000
})

adminHttp.interceptors.request.use((config) => {
  const token = getToken()
  if (token) config.headers.Authorization = `Bearer ${token}`
  config.headers['tenant-id'] = TENANT_ID
  return config
})

export const internalHttp = axios.create({
  baseURL: import.meta.env.VITE_INTERNAL_API || '/api',
  timeout: 15000
})

internalHttp.interceptors.request.use((config) => {
  if (INTERNAL_TOKEN) config.headers['X-Internal-Token'] = INTERNAL_TOKEN
  return config
})

attachResponseHandler(adminHttp)
attachResponseHandler(internalHttp)
