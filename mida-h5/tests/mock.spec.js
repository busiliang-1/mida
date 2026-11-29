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
    const transfer = call('POST', '/transfers', { payeeId: '2001', amount: 260, scene: 1 })
    expect(transfer.data.status).toBe(1)
    expect(transfer.data.delayUntil).not.toBe('')

    const small = call('POST', '/transfers', { payeeId: '2001', amount: 20, scene: 1 })
    expect(small.data.status).toBe(2)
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
