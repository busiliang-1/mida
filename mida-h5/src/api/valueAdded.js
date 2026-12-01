import { get, post } from './request'

// 后端增值服务只有下单和订单状态，没有商品目录、收银台和目标内容绑定。
export function createValueAddedOrder({ type, targetId }) {
  return post('/value-added-orders', { type, targetId }, {
    idempotent: true,
    idempotencySignature: `value-added ${type} ${targetId || ''}`
  })
}

export function getOrderStatus(orderNo) {
  return get(`/orders/${orderNo}`)
}
