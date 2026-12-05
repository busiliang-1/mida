import { describe, it, expect, vi, beforeEach } from 'vitest'

vi.mock('@/api/request', () => ({ request: vi.fn() }))

import { request } from '@/api/request'
import { uploadImage } from '@/api/modules/file'
const requestMock = vi.mocked(request)

function png(size = 100): File {
  return new File([new Uint8Array(size)], 'a.png', { type: 'image/png' })
}

describe('files/upload 契约（前端甲 2026-12-05）', () => {
  beforeEach(() => requestMock.mockReset())

  it('走 /api/v1/files/upload，取返回的 url，并带 FormData', async () => {
    requestMock.mockResolvedValue({ url: 'http://static/x.png', name: 'x.png', size: 100 })
    const url = await uploadImage(png())
    expect(url).toBe('http://static/x.png')
    expect(requestMock).toHaveBeenCalledTimes(1)
    const cfg = requestMock.mock.calls[0][0]
    expect(cfg.url).toBe('/api/v1/files/upload')
    expect(cfg.method).toBe('POST')
    expect(cfg.headers?.['Content-Type']).toBe('multipart/form-data')
    expect(cfg.data).toBeInstanceOf(FormData)
  })

  it('拒绝不支持的类型和超过 5MB 的文件', async () => {
    await expect(uploadImage(new File(['x'], 'a.txt', { type: 'text/plain' }))).rejects.toThrow('仅支持')
    await expect(uploadImage(png(5 * 1024 * 1024 + 1))).rejects.toThrow('5MB')
    expect(requestMock).not.toHaveBeenCalled()
  })

  it('响应缺少 url 时抛错，不返回 undefined', async () => {
    requestMock.mockResolvedValue({ name: 'x.png', size: 100 })
    await expect(uploadImage(png())).rejects.toThrow('图片上传失败')
  })
})
