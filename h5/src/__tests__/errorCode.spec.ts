import { describe, it, expect } from 'vitest'
import { ApiError, messageOf } from '@/utils/error'

describe('未登录业务码归一（测试端实测复核 P1-2）', () => {
  it('后端 HTTP 200 + body.code=401 归一为 1002，isUnauthorized 置位', () => {
    const e = new ApiError(401, '账号未登录')
    expect(e.code).toBe(1002)
    expect(e.isUnauthorized).toBe(true)
    expect(messageOf(e.code)).toBe('请先登录')
  })

  it('契约码 1002 保持原样，归一不影响既有错误码', () => {
    const e = new ApiError(1002, '请先登录')
    expect(e.code).toBe(1002)
    expect(e.isUnauthorized).toBe(true)
    expect(new ApiError(1003, '等级不足').isAuthInsufficient).toBe(true)
    expect(new ApiError(2001, '重复请求').isDuplicate).toBe(true)
    expect(new ApiError(1001, '参数有误').code).toBe(1001)
  })
})
