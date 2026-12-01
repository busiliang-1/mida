import { beforeEach, describe, expect, it } from 'vitest'
import { handleMock } from '@/mock/handler'
import { loadState, resetState, saveState } from '@/mock/state'
import { filterFriends, isFriend, matchedAtText, normalizeMatch } from '@/utils/friendList'
import { addFriendRequest, clearFriendRequest, loadFriendRequests } from '@/utils/friendRequests'

function call(method, url, data, params) {
  return handleMock({ method, url, data, params })
}

describe('friend list helpers', () => {
  it('normalizes match rows and keeps a readable fallback nickname', () => {
    const row = normalizeMatch({ userId: 2001, matchId: 8001, sessionId: 3001, createdAt: '2026-11-26 10:00:00' })
    expect(row.userId).toBe('2001')
    expect(row.matchId).toBe('8001')
    expect(row.sessionId).toBe('3001')
    expect(row.nickname).toBe('搭子2001')
    expect(normalizeMatch({}).nickname).toBe('搭子')
  })

  it('filters by nickname or user id and treats empty keyword as no filter', () => {
    const list = [
      { userId: '2001', nickname: '林一' },
      { userId: '2002', nickname: '周舟' }
    ]
    expect(filterFriends(list, '')).toHaveLength(2)
    expect(filterFriends(list, '林')).toHaveLength(1)
    expect(filterFriends(list, '2002')[0].nickname).toBe('周舟')
    expect(isFriend(list, 2001)).toBe(true)
    expect(isFriend(list, 9999)).toBe(false)
  })

  it('formats matched date as month-day', () => {
    expect(matchedAtText('2026-11-26 10:00:00')).toBe('11-26')
    expect(matchedAtText('')).toBe('')
  })
})

describe('local friend requests', () => {
  beforeEach(() => {
    localStorage.clear()
  })

  it('adds, deduplicates and clears requests', () => {
    expect(loadFriendRequests()).toEqual([])
    addFriendRequest({ userId: '2002', nickname: '周舟' })
    addFriendRequest({ userId: '2002', nickname: '周舟' })
    expect(loadFriendRequests()).toHaveLength(1)
    expect(loadFriendRequests()[0].nickname).toBe('周舟')
    expect(clearFriendRequest('2002')).toEqual([])
  })
})

describe('mock friend endpoints', () => {
  beforeEach(() => {
    localStorage.clear()
    resetState()
  })

  it('returns the matched friends with pagination fields', () => {
    const result = call('GET', '/matches', null, { size: 20 })
    expect(result.code).toBe(0)
    expect(result.data.list).toHaveLength(2)
    expect(result.data.list.map((item) => item.nickname)).toEqual(['林一', '周舟'])
    expect(result.data.hasMore).toBe(false)
    expect(result.data.remainQuota).toBe(8)
  })

  it('adds a friend after a mutual like and creates a session', () => {
    const state = loadState()
    state.user.authLevel = 2
    saveState(state)

    const result = call('POST', '/matches/swipes', { targetId: '2003', action: 1 })
    expect(result.code).toBe(0)
    expect(result.data.matched).toBe(true)
    expect(result.data.sessionId).toBeTruthy()

    const friends = call('GET', '/matches', null, { size: 20 })
    expect(friends.data.list.some((item) => item.userId === '2003')).toBe(true)

    const detail = call('GET', `/sessions/${result.data.sessionId}`)
    expect(detail.data.members.some((item) => item.userId === '2003')).toBe(true)
  })

  it('keeps a one-way add pending instead of creating a friend', () => {
    const state = loadState()
    state.user.authLevel = 2
    saveState(state)

    const result = call('POST', '/matches/swipes', { targetId: '2002', action: 1 })
    expect(result.data.matched).toBe(false)
    expect(result.data.sessionId).toBe('')
  })

  it('creates a transfer whose payee is a friend', () => {
    const state = loadState()
    state.user.authLevel = 2
    saveState(state)
    call('POST', '/auth/pay-password', { newPayPassword: '246810' })

    const result = call('POST', '/transfers', {
      payeeId: '2001', amount: 10, scene: 1, remark: '羽毛球场地', payPassword: '246810'
    })
    expect(result.code).toBe(0)
    expect(result.data.transferNo).toBeTruthy()

    const list = call('GET', '/transfers', null, { direction: 1, size: 20 })
    expect(list.data.list.some((item) => String(item.payeeId) === '2001' && Number(item.direction) === 1)).toBe(true)
  })
})
