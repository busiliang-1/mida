import { beforeEach, describe, expect, it } from 'vitest'
import { handleMock } from '@/mock/handler'
import { loadState, resetState, saveState } from '@/mock/state'

function call(method, url, data, params) {
  return handleMock({ method, url, data, params })
}

describe('mock secondhand market', () => {
  beforeEach(() => {
    localStorage.clear()
    resetState()
  })

  it('lists only other sellers items on sale and supports category and keyword filters', () => {
    const all = call('GET', '/secondhand/items', null, { size: 20 })
    expect(all.code).toBe(0)
    expect(all.data.list).toHaveLength(5)
    expect(all.data.list.every((item) => item.status === 1)).toBe(true)
    expect(all.data.list.some((item) => item.itemId === 'S1006')).toBe(false)

    const search = call('GET', '/secondhand/items', null, { size: 20, keyword: '自行车' })
    expect(search.data.list).toHaveLength(1)
    expect(search.data.list[0].itemId).toBe('S1001')

    const sport = call('GET', '/secondhand/items', null, { size: 20, category: '运动' })
    expect(sport.data.list).toHaveLength(2)
  })

  it('returns item detail with seller information', () => {
    const result = call('GET', '/secondhand/items/S1001')
    expect(result.code).toBe(0)
    expect(result.data.item.title).toContain('自行车')
    expect(result.data.seller.nickname).toBe('阿甘')
    expect(result.data.seller.schoolName).toBe('西昌学院')
  })

  it('creates and pays an order, then marks the item sold', () => {
    const state = loadState()
    state.user.authLevel = 2
    saveState(state)

    const created = call('POST', '/secondhand/orders', { itemId: 'S1001' })
    expect(created.code).toBe(0)
    expect(created.data.order.status).toBe(1)
    expect(created.data.order.amount).toBe('320.00')

    const paid = call('POST', `/secondhand/orders/${created.data.order.orderNo}/payment`)
    expect(paid.code).toBe(0)
    expect(paid.data.order.status).toBe(2)

    const after = loadState()
    expect(after.wallet.available).toBe('960.00')
    expect(after.secondhandItems.find((item) => item.itemId === 'S1001').status).toBe(2)

    const buyerOrders = call('GET', '/secondhand/orders', null, { role: 'buyer', size: 20 })
    expect(buyerOrders.data.list.some((order) => order.orderNo === created.data.order.orderNo)).toBe(true)
  })

  it('lets the seller ship and the buyer confirm receipt', () => {
    const state = loadState()
    const order = state.secondhandOrders.find((item) => item.orderNo === 'SH20261128002')
    order.buyerId = state.user.userId
    order.buyerName = state.user.nickname
    saveState(state)

    const shipped = call('POST', `/secondhand/orders/${order.orderNo}/shipping`)
    expect(shipped.code).toBe(0)
    expect(shipped.data.order.status).toBe(3)

    const received = call('POST', `/secondhand/orders/${order.orderNo}/receipt`)
    expect(received.code).toBe(0)
    expect(received.data.order.status).toBe(4)

    const sellerOrders = call('GET', '/secondhand/orders', null, { role: 'seller', size: 20 })
    expect(sellerOrders.data.list.some((item) => item.orderNo === order.orderNo)).toBe(true)
  })

  it('publishes own items and opens a chat session with the seller', () => {
    const state = loadState()
    state.user.authLevel = 2
    saveState(state)

    const published = call('POST', '/secondhand/items', {
      title: '旧机械键盘，手感正常',
      price: 45,
      originalPrice: 199,
      category: '数码',
      condition: '七成新',
      cityCode: '513401',
      description: '青轴，送键帽'
    })
    expect(published.code).toBe(0)
    expect(published.data.item.status).toBe(1)
    expect(published.data.item.sellerId).toBe(state.user.userId)

    const mine = call('GET', '/secondhand/items', null, { mine: 1, size: 20 })
    expect(mine.data.list.some((item) => item.itemId === published.data.item.itemId)).toBe(true)

    const session = call('POST', '/sessions', { targetId: '2003', bizType: 3, bizNo: 'S1001' })
    expect(session.code).toBe(0)
    expect(session.data.sessionId).toBeTruthy()

    const detail = call('GET', `/sessions/${session.data.sessionId}`)
    expect(detail.data.members.some((member) => member.userId === '2003')).toBe(true)
  })
})
