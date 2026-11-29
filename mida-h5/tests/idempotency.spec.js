import { beforeEach, describe, expect, it } from 'vitest'
import {
  clearAllIdempotencyKeys,
  dropIdempotencyKey,
  signRequest,
  takeIdempotencyKey
} from '@/utils/idempotency'

describe('idempotency key', () => {
  beforeEach(() => {
    sessionStorage.clear()
    clearAllIdempotencyKeys()
  })

  it('reuses the same key for a retried request', () => {
    const signature = signRequest('post', '/transfers', { amount: 12.5 })
    const first = takeIdempotencyKey(signature)
    const second = takeIdempotencyKey(signature)
    expect(first).toBe(second)
    expect(first).not.toBe('')
  })

  it('creates a new key for a different payload', () => {
    const a = takeIdempotencyKey(signRequest('post', '/transfers', { amount: 12.5 }))
    const b = takeIdempotencyKey(signRequest('post', '/transfers', { amount: 13 }))
    expect(a).not.toBe(b)
  })

  it('drops the key only after success', () => {
    const signature = signRequest('post', '/messages', { content: 'hi' })
    const key = takeIdempotencyKey(signature)
    dropIdempotencyKey(signature)
    const next = takeIdempotencyKey(signature)
    expect(next).not.toBe(key)
  })

  it('can drop by raw key value', () => {
    const signature = signRequest('patch', '/messages/1/recall', {})
    const key = takeIdempotencyKey(signature)
    dropIdempotencyKey(key)
    expect(takeIdempotencyKey(signature)).not.toBe(key)
  })
})
