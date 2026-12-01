import { describe, expect, it } from 'vitest'
import { BIZ_ERRORS, DEFAULT_ERROR, ERROR_ACTIONS, errorTextOf, resolveBizError } from '@/constants/errorCode'

describe('error code mapping', () => {
  it('maps auth errors to login or verify actions', () => {
    expect(resolveBizError(1002).action).toBe(ERROR_ACTIONS.LOGIN)
    expect(resolveBizError(1003).action).toBe(ERROR_ACTIONS.VERIFY)
  })

  it('keeps 2001 as retry-only wording', () => {
    expect(BIZ_ERRORS[2001].action).toBe(ERROR_ACTIONS.RETRY)
    expect(BIZ_ERRORS[2001].message).toContain('正在处理中')
    expect(BIZ_ERRORS[2001].message).not.toContain('已返回首次结果')
  })

  it('covers transfer and content domains', () => {
    expect(BIZ_ERRORS[3001].action).toBe(ERROR_ACTIONS.RECHARGE)
    expect(BIZ_ERRORS[3002].action).toBe(ERROR_ACTIONS.QUOTA)
    expect(BIZ_ERRORS[3003].action).toBe(ERROR_ACTIONS.RISK)
    expect(BIZ_ERRORS[4001].action).toBe(ERROR_ACTIONS.CONTENT)
  })

  it('falls back to default error for unknown codes', () => {
    const resolved = resolveBizError(999999)
    expect(resolved.action).toBe(DEFAULT_ERROR.action)
    expect(resolved.message).toBe(DEFAULT_ERROR.message)
  })

  it('exposes text lookup without inventing copy', () => {
    expect(errorTextOf(1004)).toBe(BIZ_ERRORS[1004].message)
    expect(errorTextOf(123456)).toBe(DEFAULT_ERROR.message)
  })
})
