import { get, post } from './request'

export function getWallet() {
  return get('/wallet')
}

/** 钱包充值：金额 + 支付密码，成功后余额立即到账 */
export function rechargeWallet(payload) {
  return post(
    '/wallet/recharges',
    { amount: Number(payload.amount), payPassword: payload.payPassword },
    { idempotent: true, idempotencySignature: `recharge ${payload.amount}` }
  )
}

/** 支付记录（会员/增值/二手/充值统一流水） */
export function listPayRecords({ cursor, size = 10 } = {}) {
  return get('/payments', { cursor, size })
}

export function getPayable(orderNo) {
  return get(`/payments/${orderNo}`)
}

/** 通用支付：会员/增值/二手/充值都走支付中心，必须带支付密码 */
export function payOrder(payload) {
  return post(
    '/payments',
    { orderNo: payload.orderNo, payPassword: payload.payPassword },
    { idempotent: true, idempotencySignature: `pay ${payload.orderNo}` }
  )
}

export function createTransfer(payload) {
  return post('/transfers', payload, {
    idempotent: true,
    idempotencySignature: `transfer ${payload.payeeId} ${payload.amount} ${payload.scene}`
  })
}

export function listTransfers({ direction, cursor, size = 10 } = {}) {
  return get('/transfers', { direction, cursor, size })
}

export function getTransfer(transferNo) {
  return get(`/transfers/${transferNo}`)
}

export function confirmReceipt(transferNo) {
  return post(`/transfers/${transferNo}/receipt`, {}, {
    idempotent: true,
    idempotencySignature: `receipt ${transferNo}`
  })
}

export function rejectTransfer(transferNo) {
  return post(`/transfers/${transferNo}/rejection`, {}, {
    idempotent: true,
    idempotencySignature: `transfer-reject ${transferNo}`
  })
}

export function cancelTransfer(transferNo) {
  return post(`/transfers/${transferNo}/cancellation`, {}, {
    idempotent: true,
    idempotencySignature: `transfer-cancel ${transferNo}`
  })
}

export function getSplit(splitId) {
  return get(`/splits/${splitId}`)
}

export function setSplitTotal(splitId, totalAmount) {
  return post(`/splits/${splitId}/total`, { totalAmount }, {
    idempotent: true,
    idempotencySignature: `split-total ${splitId} ${totalAmount}`
  })
}

export function confirmSplit(splitId, confirm) {
  return post(`/splits/${splitId}/confirmations`, { confirm }, {
    idempotent: true,
    idempotencySignature: `split-confirm ${splitId} ${confirm}`
  })
}

export function getOrder(orderNo) {
  return get(`/orders/${orderNo}`)
}
