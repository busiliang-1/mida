import { get, post } from './request'

export function getWallet() {
  return get('/wallet')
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
