import { beforeEach, describe, expect, it } from 'vitest'
import { handleMock } from '@/mock/handler'
import { resetState } from '@/mock/state'

function call(method, url, data, params) {
  return handleMock({ method, url, data, params })
}

describe('mock api', () => {
  beforeEach(() => {
    localStorage.clear()
    resetState()
  })

  it('issues a token on login and returns profile at L1', () => {
    const login = call('POST', '/auth/sessions', { phone: '11111111111', code: '123456' })
    expect(login.code).toBe(0)
    expect(login.data.accessToken).toContain('mock-access')

    const profile = call('GET', '/users/profile')
    expect(profile.data.authLevel).toBe(1)
  })

  it('blocks demand creation before L2 with code 1003', () => {
    const result = call('POST', '/demands', { title: 't', activityType: '运动' })
    expect(result.code).toBe(1003)
  })

  it('raises level after real-name verification and allows demand creation', () => {
    call('POST', '/auth/verifications', { authType: 1 })
    expect(call('GET', '/users/profile').data.authLevel).toBe(2)

    const created = call('POST', '/demands', {
      title: '周末桌游',
      activityType: '学习',
      startTime: '2026-11-28 19:00:00',
      locationName: '图书馆',
      cityCode: '513401',
      needCount: 4
    })
    expect(created.code).toBe(0)
    expect(created.data.status).toBe(1)
  })

  it('returns delayed status for medium risk transfer', () => {
    call('POST', '/auth/verifications', { authType: 1 })
    call('POST', '/auth/pay-password', { newPayPassword: '246810' })
    const transfer = call('POST', '/transfers', { payeeId: '2001', amount: 260, scene: 1, payPassword: '246810' })
    expect(transfer.data.status).toBe(1)
    expect(transfer.data.delayUntil).not.toBe('')

    const small = call('POST', '/transfers', { payeeId: '2001', amount: 20, scene: 1, payPassword: '246810' })
    expect(small.data.status).toBe(2)
  })

  it('keeps pay password state after setting it', () => {
    expect(call('GET', '/auth/pay-password').data.set).toBe(false)

    const set = call('POST', '/auth/pay-password', { newPayPassword: '246810' })
    expect(set.code).toBe(0)

    // 回归：设置完必须读回 set=true，否则转账页会再次把用户推去"设置支付密码"
    const state = call('GET', '/auth/pay-password')
    expect(state.data.set).toBe(true)
    expect(state.data.remainAttempts).toBe(5)
  })

  it('rejects pay password that is not 6 digits', () => {
    expect(call('POST', '/auth/pay-password', { newPayPassword: '123' }).code).toBe(1001)
    expect(call('POST', '/auth/pay-password', { newPayPassword: 'abcdef' }).code).toBe(1001)
    expect(call('GET', '/auth/pay-password').data.set).toBe(false)
  })

  it('requires old pay password when changing', () => {
    call('POST', '/auth/pay-password', { newPayPassword: '246810' })
    expect(call('POST', '/auth/pay-password', { newPayPassword: '111111' }).code).toBe(5003)
    expect(call('POST', '/auth/pay-password', { oldPayPassword: '000000', newPayPassword: '111111' }).code).toBe(5003)

    const changed = call('POST', '/auth/pay-password', { oldPayPassword: '246810', newPayPassword: '111111' })
    expect(changed.code).toBe(0)
  })

  it('blocks transfer without pay password and on wrong password', () => {
    call('POST', '/auth/verifications', { authType: 1 })

    const noPassword = call('POST', '/transfers', { payeeId: '2001', amount: 10, scene: 1 })
    expect(noPassword.code).toBe(5002)

    call('POST', '/auth/pay-password', { newPayPassword: '246810' })
    const wrong = call('POST', '/transfers', { payeeId: '2001', amount: 10, scene: 1, payPassword: '000000' })
    expect(wrong.code).toBe(5003)
    expect(call('GET', '/auth/pay-password').data.remainAttempts).toBe(4)
  })

  it('freezes payment after 5 wrong pay passwords', () => {
    call('POST', '/auth/verifications', { authType: 1 })
    call('POST', '/auth/pay-password', { newPayPassword: '246810' })

    for (let i = 0; i < 4; i += 1) {
      expect(call('POST', '/transfers', { payeeId: '2001', amount: 10, scene: 1, payPassword: '000000' }).code).toBe(5003)
    }
    const fifth = call('POST', '/transfers', { payeeId: '2001', amount: 10, scene: 1, payPassword: '000000' })
    expect(fifth.code).toBe(5006)

    const state = call('GET', '/auth/pay-password')
    expect(state.data.frozen).toBe(true)
    expect(state.data.freezeSeconds).toBeGreaterThan(0)

    // 冻结期内即使密码正确也不放行
    expect(call('POST', '/transfers', { payeeId: '2001', amount: 10, scene: 1, payPassword: '246810' }).code).toBe(5006)
  })

  it('tracks login password state in mock', () => {
    expect(call('GET', '/auth/password').data.set).toBe(false)
    expect(call('PUT', '/auth/password', { newPassword: '12345678' }).code).toBe(1001)
    expect(call('PUT', '/auth/password', { newPassword: 'mida2026' }).code).toBe(0)
    expect(call('GET', '/auth/password').data.set).toBe(true)
    expect(call('PUT', '/auth/password', { newPassword: 'mida2027' }).code).toBe(1001009)
  })

  it('returns empty card payload for unknown bizNo', () => {
    const card = call('GET', '/cards/1/NOT_EXIST')
    expect(card.data.card).toEqual({})
  })

  it('pages demands by cursor', () => {
    const first = call('GET', '/demands', null, { size: 2 })
    expect(first.data.list).toHaveLength(2)
    expect(first.data.hasMore).toBe(true)
    const second = call('GET', '/demands', null, { size: 2, cursor: first.data.nextCursor })
    expect(second.data.list[0].demandId).not.toBe(first.data.list[0].demandId)
  })
})
