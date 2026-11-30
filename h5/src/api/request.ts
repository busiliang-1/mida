// 请求层（与前端甲共用约定，本文件为内容页依赖的最小实现）
// - Authorization: Bearer <JWT>
// - 写方法自动带 Idempotency-Key；调用方可显式传入并复用（重试沿用旧 key）
// - baseURL 每次请求取运行时地址（A3 壳内改 IP 无需重打包）
// - 响应统一 {code,message,traceId,data}，成功返回 data，失败抛 ApiError
import axios, { type AxiosRequestConfig, type Method } from 'axios'
import { ApiError } from '@/utils/error'
import { newIdempotencyKey } from '@/utils/idempotency'
import { getApiBase } from '@/api/base'

const TOKEN_KEY = 'mida_access_token'

export function getToken(): string | null {
  return localStorage.getItem(TOKEN_KEY)
}

export function setToken(token: string): void {
  localStorage.setItem(TOKEN_KEY, token)
}

export function clearToken(): void {
  localStorage.removeItem(TOKEN_KEY)
}

const WRITE_METHODS: Method[] = ['POST', 'PUT', 'PATCH', 'DELETE']

const instance = axios.create({
  timeout: 15000,
  headers: { 'Content-Type': 'application/json' },
})

instance.interceptors.request.use((config) => {
  // baseURL 显式留空的请求（接口清单外的文件服务等）按 url 原样发，不再套 /api/v1
  if (config.baseURL === undefined) {
    config.baseURL = getApiBase()
  }
  const token = getToken()
  if (token) {
    config.headers.set('Authorization', `Bearer ${token}`)
  }
  const method = (config.method ?? 'get').toUpperCase() as Method
  if (WRITE_METHODS.includes(method)) {
    // 幂等键：调用方已显式传入（重试沿用旧 key）时不覆盖
    if (!config.headers.has('Idempotency-Key')) {
      config.headers.set('Idempotency-Key', newIdempotencyKey())
    }
  }
  return config
})

instance.interceptors.response.use(
  (resp) => {
    const body = resp.data
    if (body && typeof body === 'object' && 'code' in body) {
      if (body.code === 0) return body.data
      throw new ApiError(body.code, body.message, body.traceId)
    }
    return body
  },
  (err) => {
    if (err instanceof ApiError) return Promise.reject(err)
    const res = err?.response
    // 网关/业务可能用非 2xx 包同样的 {code,message}，优先取业务码
    if (res && typeof res.data?.code === 'number' && res.data.code !== 0) {
      throw new ApiError(res.data.code, res.data.message, res.data.traceId)
    }
    if (res?.status === 401) {
      throw new ApiError(1002, '登录已过期，请重新登录')
    }
    throw new ApiError(5001, err?.message || '网络异常')
  },
)

/** 统一请求入口；写操作在 config.headers 传 Idempotency-Key 可让重试沿用旧 key */
export async function request<T = unknown>(config: AxiosRequestConfig): Promise<T> {
  const res = await instance.request<T>(config)
  return res as T
}

/** 给写接口带上调用方持有的幂等键（不传则退化为请求层自动生成） */
export function idemHeaders(key?: string): AxiosRequestConfig | undefined {
  return key ? { headers: { 'Idempotency-Key': key } } : undefined
}

export const http = {
  get: <T = unknown>(url: string, params?: object, config?: AxiosRequestConfig) =>
    request<T>({ url, method: 'GET', params, ...config }),
  post: <T = unknown>(url: string, data?: object, config?: AxiosRequestConfig) =>
    request<T>({ url, method: 'POST', data, ...config }),
  put: <T = unknown>(url: string, data?: object, config?: AxiosRequestConfig) =>
    request<T>({ url, method: 'PUT', data, ...config }),
  patch: <T = unknown>(url: string, data?: object, config?: AxiosRequestConfig) =>
    request<T>({ url, method: 'PATCH', data, ...config }),
  delete: <T = unknown>(url: string, config?: AxiosRequestConfig) =>
    request<T>({ url, method: 'DELETE', ...config }),
}
