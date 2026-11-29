import { beforeEach, describe, expect, it } from 'vitest'
import { handleMock } from '@/mock/handler'
import { resetState } from '@/mock/state'
import { validateAvatarUrl, validateNickname, validateSignature } from '@/utils/profileRules'

function call(method, url, data) {
  return handleMock({ method, url, data })
}

describe('profile rules', () => {
  it('trims nickname and rejects empty or overlong values', () => {
    expect(validateNickname('  小陈  ')).toEqual({ ok: true, value: '小陈' })
    expect(validateNickname('   ').ok).toBe(false)
    expect(validateNickname('x'.repeat(33)).ok).toBe(false)
  })

  it('limits signature to 100 chars', () => {
    expect(validateSignature(' 找搭子 ')).toEqual({ ok: true, value: '找搭子' })
    expect(validateSignature('x'.repeat(101)).ok).toBe(false)
  })

  it('accepts empty avatar url and rejects non-http value', () => {
    expect(validateAvatarUrl('')).toEqual({ ok: true, value: '' })
    expect(validateAvatarUrl('ftp://a.png').ok).toBe(false)
    expect(validateAvatarUrl('https://a.png').ok).toBe(true)
  })
})

describe('profile update api', () => {
  beforeEach(() => {
    localStorage.clear()
    resetState()
  })

  it('persists nickname and signature', () => {
    const result = call('PUT', '/users/profile', { nickname: ' 秀英 ', signature: '计科 2024' })
    expect(result.code).toBe(0)
    expect(result.data.updated).toBe(true)
    const profile = call('GET', '/users/profile')
    expect(profile.data.nickname).toBe('秀英')
    expect(profile.data.signature).toBe('计科 2024')
  })

  it('rejects blank nickname with 1001', () => {
    const result = call('PUT', '/users/profile', { nickname: '   ' })
    expect(result.code).toBe(1001)
  })

  it('rejects overlong nickname with 1001', () => {
    const result = call('PUT', '/users/profile', { nickname: 'x'.repeat(33) })
    expect(result.code).toBe(1001)
  })
})
