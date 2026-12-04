// 幂等键约定：写接口必带 Idempotency-Key，重试沿用旧 key。
// 口径见 接口与测试速查.md §1。

export function newIdempotencyKey(): string {
  if (typeof crypto !== 'undefined' && 'randomUUID' in crypto) {
    return crypto.randomUUID().replace(/-/g, '')
  }
  return `${Date.now().toString(16)}${Math.random().toString(16).slice(2)}`.slice(0, 32)
}

export interface IdempotencyKeyFn {
  /** 取当前 key：首次调用生成，之后一直返回同一个（重试沿用） */
  (): string
  /** 业务成功后调用：下次提交视为新请求，避免第二笔被后端按 2001 当重复 */
  reset(): void
}

/**
 * 为一次写操作创建可复用的幂等键。首次提交与重试都传同一个实例的返回值，
 * 保证重试沿用旧 key（重复请求返回 2001 + 首次结果）；成功后记得 reset()。
 */
export function createIdempotency(): IdempotencyKeyFn {
  let key: string | null = null
  const next = (() => {
    if (!key) key = newIdempotencyKey()
    return key
  }) as IdempotencyKeyFn
  next.reset = () => {
    key = null
  }
  return next
}
