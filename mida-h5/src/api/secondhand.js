import { get, patch, post } from './request'

export function listSecondhandItems({ cursor, size = 10, category, keyword, cityCode, sort, mine } = {}) {
  return get('/secondhand/items', { cursor, size, category, keyword, cityCode, sort, mine })
}

export function getSecondhandItem(itemId) {
  return get(`/secondhand/items/${itemId}`)
}

export function createSecondhandItem(payload) {
  return post('/secondhand/items', payload, {
    idempotent: true,
    idempotencySignature: `secondhand-item ${payload.title} ${payload.price}`
  })
}

export function updateSecondhandItem(itemId, payload) {
  return patch(`/secondhand/items/${itemId}`, payload, {
    idempotent: true,
    idempotencySignature: `secondhand-item-status ${itemId} ${payload.status}`
  })
}

export function createSecondhandOrder(payload) {
  return post('/secondhand/orders', payload, {
    idempotent: true,
    idempotencySignature: `secondhand-order ${payload.itemId}`
  })
}

export function listSecondhandOrders({ cursor, size = 10, role = 'buyer', status } = {}) {
  return get('/secondhand/orders', { cursor, size, role, status })
}

export function paySecondhandOrder(orderNo) {
  return post(`/secondhand/orders/${orderNo}/payment`, {}, {
    idempotent: true,
    idempotencySignature: `secondhand-pay ${orderNo}`
  })
}

export function shipSecondhandOrder(orderNo) {
  return post(`/secondhand/orders/${orderNo}/shipping`, {}, {
    idempotent: true,
    idempotencySignature: `secondhand-ship ${orderNo}`
  })
}

export function confirmSecondhandOrder(orderNo) {
  return post(`/secondhand/orders/${orderNo}/receipt`, {}, {
    idempotent: true,
    idempotencySignature: `secondhand-receipt ${orderNo}`
  })
}

export function cancelSecondhandOrder(orderNo) {
  return post(`/secondhand/orders/${orderNo}/cancellation`, {}, {
    idempotent: true,
    idempotencySignature: `secondhand-cancel ${orderNo}`
  })
}

// 真实后端没有担保交易，只有线下确认完成；卖家确认后订单结束。
export function confirmOfflineOrder(orderId) {
  return patch(`/goods-orders/${orderId}/confirm`, {}, {
    idempotent: true,
    idempotencySignature: `goods-confirm ${orderId}`
  })
}
