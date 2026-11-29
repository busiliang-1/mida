import { get, post } from './request'

export function getMembership() {
  return get('/membership')
}

export function listMembershipOrders({ cursor, size = 10 } = {}) {
  return get('/membership/orders', { cursor, size })
}

export function createMembershipOrder(payload) {
  return post('/membership/orders', payload, {
    idempotent: true,
    idempotencySignature: `membership-order ${payload.planId}`
  })
}

// 增值服务订单页面在 api/valueAdded.js，这里保留导出兼容旧调用。
export { createValueAddedOrder } from './valueAdded'
