import { describe, it, expect, vi } from 'vitest'
import { call } from '@/bridge'

describe('Bridge.call（Promise + 超时 + 只 resolve 一次）', () => {
  it('超时按失败返回 5001，且只 resolve 一次', async () => {
    vi.useFakeTimers()
    const never = () => new Promise<never>(() => {})
    let settled = 0
    const p = call('location.get', { timeout: 1000 }, never, undefined)
    p.then(() => {
      settled++
    })
    vi.advanceTimersByTime(1000)
    const res = await p
    expect(res.code).toBe(5001)
    expect(settled).toBe(1)
    vi.useRealTimers()
  })

  it('处理器先完成即胜出，后完成的回调不覆盖', async () => {
    let resolveWeb!: (r: { code: number; data: number }) => void
    const web = () => new Promise<{ code: number; data: number }>((r) => (resolveWeb = r))
    const p = call('pay.open', { timeout: 5000 }, undefined, web)
    resolveWeb({ code: 0, data: 1 })
    const res = await p
    expect(res.code).toBe(0)
    expect(res.data).toBe(1)
  })

  it('无可用实现时返回 5001', async () => {
    const res = await call('unknown', {}, undefined, undefined)
    expect(res.code).toBe(5001)
  })
})
