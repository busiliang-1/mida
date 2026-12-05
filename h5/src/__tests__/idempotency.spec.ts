import { describe, it, expect } from 'vitest'
import { createIdempotency, newIdempotencyKey } from '@/utils/idempotency'

describe('幂等键', () => {
  it('生成 ≤32 位的 key', () => {
    expect(newIdempotencyKey().length).toBeLessThanOrEqual(32)
  })

  it('重试沿用同一个 key（写操作幂等）', () => {
    const next = createIdempotency()
    const first = next()
    expect(next()).toBe(first)
    expect(next()).toBe(first)
  })

  it('不同实例生成不同 key', () => {
    const a = createIdempotency()
    const b = createIdempotency()
    expect(a()).not.toBe(b())
  })

  // 回归：成功后不 reset 会让第二笔业务被判成 2001 重复请求
  it('reset 后换新 key（成功再提交不被当重复）', () => {
    const next = createIdempotency()
    const first = next()
    next.reset()
    const second = next()
    expect(second).not.toBe(first)
    expect(next()).toBe(second)
  })
})
