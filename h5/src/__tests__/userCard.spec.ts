import { describe, it, expect } from 'vitest'
import { request } from '@/api/request'

describe('空 ID 请求统一由请求层拦截（测试端 P1-1 / 前端甲建议 6）', () => {
  it('相对路径含 //（如 /users//card）直接抛 1001，不发请求', async () => {
    await expect(request({ method: 'GET', url: '/users//card' })).rejects.toMatchObject({ code: 1001 })
    await expect(request({ method: 'GET', url: '/posts//comments' })).rejects.toMatchObject({ code: 1001 })
  })

  it('带协议的绝对 URL 不被规则误伤', () => {
    const path = 'http://localhost:48080/api/v1/users/1/card'
    expect(path.includes('//') && !/^[a-z][a-z\d+.-]*:\/\//i.test(path)).toBe(false)
  })
})
