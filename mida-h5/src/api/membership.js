import { get, post } from './request'

// 会员中心：状态与套餐都以后端为准（/membership 一次返回），价格不再写死在前端。
export function getMembership() {
  return get('/membership')
}

export function listMembershipOrders({ cursor, size = 10 } = {}) {
  return get('/membership/orders', { cursor, size }).then((page) => ({
    list: (page?.list || []).map((order) => ({
      orderNo: order.orderNo,
      planId: order.planId,
      planName: order.planName || '会员',
      amount: Number(order.amount || 0),
      status: Number(order.status || 0),
      payDeadline: order.payDeadline || '',
      createdAt: order.createTime || ''
    })),
    nextCursor: page?.nextCursor || '',
    hasMore: Boolean(page?.hasMore)
  }))
}

/** 会员下单：不传 payPassword 只建单（3 分钟内需付款），传了直接扣款生效 */
export function createMembershipOrder(payload) {
  return post(
    '/membership/orders',
    { planId: payload.planId, payPassword: payload.payPassword || null },
    { idempotent: true, idempotencySignature: `membership-order ${payload.planId}` }
  )
}

// 增值服务订单页面在 api/valueAdded.js，这里保留导出兼容旧调用。
export { createValueAddedOrder } from './valueAdded'
