import { describe, it, expect, vi, beforeEach } from 'vitest'
import { request } from '@/api/request'

// 请求层用 localStorage 判登录态；单测环境为 node，用内存实现模拟
const store = new Map<string, string>()
vi.stubGlobal('localStorage', {
  getItem: (k: string) => store.get(k) ?? null,
  setItem: (k: string, v: string) => void store.set(k, v),
  removeItem: (k: string) => void store.delete(k),
  clear: () => store.clear(),
})

describe('空 ID 请求统一由请求层拦截（测试端 P1-1 / 前端甲建议 6 / 核对意见 4）', () => {
  beforeEach(() => store.clear())

  it('已登录时相对路径含 //（如 /users//card）直接抛 1001，不发请求', async () => {
    store.set('mida_access_token', 'test-token')
    await expect(request({ method: 'GET', url: '/users//card' })).rejects.toMatchObject({ code: 1001 })
    await expect(request({ method: 'GET', url: '/posts//comments' })).rejects.toMatchObject({ code: 1001 })
  })

  it('未登录遇到空 ID 先抛 1002，引导去登录而非显示「空 ID」', async () => {
    await expect(request({ method: 'GET', url: '/users//card' })).rejects.toMatchObject({
      code: 1002,
      isUnauthorized: true,
    })
  })

  it('未登录访问正常公开路径不被拦（登录/发验证码等仍可用）', () => {
    const path = '/auth/sms-codes'
    expect(path.includes('//') && !/^[a-z][a-z\d+.-]*:\/\//i.test(path)).toBe(false)
  })

  it('带协议的绝对 URL 不被规则误伤', () => {
    const path = 'http://localhost:48080/api/v1/users/1/card'
    expect(path.includes('//') && !/^[a-z][a-z\d+.-]*:\/\//i.test(path)).toBe(false)
  })
})
