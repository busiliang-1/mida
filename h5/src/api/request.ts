// 请求层（与前端甲共用约定，本文件为内容页依赖的最小实现）
// - Authorization: Bearer <JWT>
// - 写方法自动带 Idempotency-Key；调用方可显式传入并复用（重试沿用旧 key）
// - baseURL 每次请求取运行时地址（A3 壳内改 IP 无需重打包）
// - 响应统一 {code,message,traceId,data}，成功返回 data，失败抛 ApiError
import axios, { type AxiosRequestConfig, type Method } from 'axios'
import { ApiError } from '@/utils/error'
import { newIdempotencyKey } from '@/utils/idempotency'
import { getApiBase } from '@/api/base'

// Mock 模式：仅开发环境且显式开启时挂 adapter，业务代码与接口层零感知。
// 打开：在 .env.development 设 VITE_MOCK=true；关掉即回到真实接口。
// 用动态 import 让 Mock 代码/种子数据不进生产包（静态 import 会被 Vite 打进 bundle）。
const USE_MOCK = import.meta.env.DEV && String(import.meta.env.VITE_MOCK).toLowerCase() === 'true'

const TOKEN_KEY = 'mida_access_token'
const REFRESH_KEY = 'mida_refresh_token'
const USER_KEY = 'mida_user_id'
const TENANT_ID = '1'

// 一次性兼容：与前端甲统一 key 后，若发现历史遗留的 token key 则迁移到新 key 并删除旧 key，
// 避免已登录用户掉线。没有旧 key 时这段是空操作；跑一个版本确认无遗留后可摘除。
const LEGACY_TOKEN_KEYS = ['access_token', 'mida_token', 'token']
function migrateLegacyToken(): void {
  try {
    if (localStorage.getItem(TOKEN_KEY)) return
    for (const key of LEGACY_TOKEN_KEYS) {
      const old = localStorage.getItem(key)
      if (old) {
        localStorage.setItem(TOKEN_KEY, old)
        localStorage.removeItem(key)
        break
      }
    }
  } catch {
    // 隐私模式/无 localStorage 时忽略
  }
}
migrateLegacyToken()

export function getToken(): string | null {
  // node（单测）/隐私模式下无 localStorage，返回 null 走未登录分支，不抛异常
  try {
    return localStorage.getItem(TOKEN_KEY)
  } catch {
    return null
  }
}

export function setToken(token: string): void {
  localStorage.setItem(TOKEN_KEY, token)
}

export function clearToken(): void {
  localStorage.removeItem(TOKEN_KEY)
  localStorage.removeItem(REFRESH_KEY)
  localStorage.removeItem(USER_KEY)
}

const WRITE_METHODS: Method[] = ['POST', 'PUT', 'PATCH', 'DELETE']

const instance = axios.create({
  timeout: 15000,
  headers: { 'Content-Type': 'application/json' },
})

// Mock adapter 异步挂载；用 promise 让首个请求等 adapter 就绪，避免首屏穿透到真实网络。
let mockReady: Promise<void> | null = null
if (USE_MOCK) {
  mockReady = import('@/mock/adapter').then(({ mockAdapter }) => {
    instance.defaults.adapter = mockAdapter
  })
}

instance.interceptors.request.use((config) => {
  // 统一拦截空 ID：相对路径里出现 //（如 /users//card）说明有参数没填（前端甲建议 6）。
  // 核对意见 4：此分支内先判登录态——未登录用户从外链进来应拿到 1002 被送去登录页，
  // 而不是看到「请求路径含空 ID」；已登录才报 1001。注意只在该分支判断，
  // 不能对全部请求强制要 token，否则登录/发验证码等公开接口会被拦掉。
  const path = config.url ?? ''
  if (path.includes('//') && !/^[a-z][a-z\d+.-]*:\/\//i.test(path)) {
    if (!getToken()) throw new ApiError(1002, '请先登录')
    throw new ApiError(1001, '请求路径含空 ID，已拦截')
  }
  // baseURL 显式留空的请求（接口清单外的文件服务等）按 url 原样发，不再套 /api/v1
  if (config.baseURL === undefined) {
    config.baseURL = getApiBase()
  }
  const token = getToken()
  if (token) {
    config.headers.set('Authorization', `Bearer ${token}`)
  }
  // 租户固定 1，由请求层统一注入（与前端甲约定：不进 localStorage）
  if (!config.headers.has('tenant-id')) {
    config.headers.set('tenant-id', TENANT_ID)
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
  if (mockReady) await mockReady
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
