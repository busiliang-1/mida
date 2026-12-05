// 图片上传：后端已提供 POST /api/v1/files/upload（前端甲 2026-12-05 实测确认）。
// 约束：jpg/png/gif/webp、单文件 ≤5MB、写接口需 Idempotency-Key；
// 返回 { url, name, size }，静态地址公开可读。走统一请求层即可自动带
// Authorization / tenant-id / Idempotency-Key，业务侧只取 url 交给发帖/挂售。
import { request } from '@/api/request'
import { getApiOrigin } from '@/api/base'
import { ApiError } from '@/utils/error'

const FILE_PATH = '/api/v1/files/upload'
const MAX_BYTES = 5 * 1024 * 1024
const ALLOWED_TYPES = ['image/jpeg', 'image/png', 'image/gif', 'image/webp']

export interface UploadResult {
  url: string
  name: string
  size: number
}

export async function uploadImage(file: File): Promise<string> {
  if (!ALLOWED_TYPES.includes(file.type)) {
    throw new ApiError(5001, '仅支持 jpg/png/gif/webp 图片')
  }
  if (file.size > MAX_BYTES) {
    throw new ApiError(5001, '图片不能超过 5MB')
  }

  const fd = new FormData()
  fd.append('file', file)

  const payload = await request<UploadResult | { url?: string }>({
    url: FILE_PATH,
    method: 'POST',
    data: fd,
    // FormData 不能走默认 application/json 头，交给浏览器自动带 boundary
    headers: { 'Content-Type': 'multipart/form-data' },
    timeout: 30000,
  })

  const url = typeof payload === 'string' ? payload : payload?.url
  if (!url) throw new ApiError(5001, '图片上传失败')
  return resolveAssetUrl(url)
}

/** 后端可能返回相对路径（/api/v1/files/static/...）：浏览器能解析，
 *  但 Capacitor 壳内页面是 http://localhost，需按运行时 API 地址拼成绝对地址。 */
export function resolveAssetUrl(url: string): string {
  if (/^(?:[a-z][a-z\d+.-]*:|\/\/)/i.test(url)) return url
  return `${getApiOrigin()}${url.startsWith('/') ? '' : '/'}${url}`
}
