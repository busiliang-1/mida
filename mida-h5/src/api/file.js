import { post } from './request'

/**
 * 上传一张图片到后端（POST /api/v1/files/upload）。
 * 后端限制：L2、jpg/png/gif/webp、单张 ≤5MB；返回 { url, name, size }。
 * url 是 /api/v1/files/static/xxx，H5 的 dev 代理会把 /api 转发到 48080，可直接给 van-image 用。
 */
export function uploadImage(file) {
  const form = new FormData()
  form.append('file', file)
  return post('/files/upload', form, {
    idempotent: true,
    idempotencySignature: `upload ${file?.name || ''} ${file?.size || 0}`
  })
}
