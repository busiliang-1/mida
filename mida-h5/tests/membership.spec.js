import { beforeEach, describe, expect, it } from 'vitest'
import { handleMock } from '@/mock/handler'
import { loadState, resetState, saveState } from '@/mock/state'
import { daysBetween } from '@/constants/membership'

function call(method, url, data, params) {
  return handleMock({ method, url, data, params })
}

function formatTime(date) {
  const pad = (value) => String(value).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`
}

describe('mock membership center', () => {
  beforeEach(() => {
    localStorage.clear()
    resetState()
  })

  it('starts with an inactive membership and no orders', () => {
    const member = call('GET', '/membership')
    expect(member.code).toBe(0)
    expect(member.data.status).toBe(0)
    expect(member.data.totalSaved).toBe('0.00')

    const orders = call('GET', '/membership/orders')
    expect(orders.data.list).toEqual([])
  })

  it('activates a plan, deducts the wallet and writes an order', () => {
    const result = call('POST', '/membership/orders', { planId: 'quarterly' })
    expect(result.code).toBe(0)
    expect(result.data.membership.status).toBe(1)
    expect(result.data.membership.planName).toBe('季卡')
    expect(result.data.membership.expireAt).toBeTruthy()

    const state = loadState()
    expect(state.wallet.available).toBe('1232.00')
    expect(state.membership.totalSaved).toBe('27.00')
    expect(state.membershipOrders).toHaveLength(1)
    expect(state.membershipOrders[0].amount).toBe('48.00')
  })

  it('extends from the remaining expiry instead of restarting', () => {
    const state = loadState()
    const oldExpire = new Date(Date.now() + 10 * 86400000)
    state.membership = {
      status: 1,
      planId: 'annual',
      planName: '年卡',
      expireAt: formatTime(oldExpire),
      totalSaved: '100.00'
    }
    saveState(state)

    const result = call('POST', '/membership/orders', { planId: 'monthly' })
    expect(result.code).toBe(0)
    expect(daysBetween(oldExpire, result.data.membership.expireAt)).toBe(30)
    expect(result.data.membership.totalSaved).toBe('107.00')
  })

  it('rejects a plan when the wallet balance is not enough', () => {
    const state = loadState()
    state.wallet.available = '10.00'
    saveState(state)

    const result = call('POST', '/membership/orders', { planId: 'annual' })
    expect(result.code).toBe(3001)
    expect(result.data).toBe(null)
  })
})
