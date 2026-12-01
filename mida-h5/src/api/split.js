import { get, post } from './request'

// 分摊单由需求成团时由后端自动创建；用户端只有按 splitId 查询、填总额、确认/拒绝。
export function getSplitDetail(splitId) {
  return get(`/splits/${splitId}`)
}

export function fillSplitTotal(splitId, totalAmount) {
  return post(`/splits/${splitId}/total`, { totalAmount: Number(totalAmount) }, {
    idempotent: true,
    idempotencySignature: `split-total ${splitId} ${totalAmount}`
  })
}

export function confirmSplit(splitId, confirm) {
  return post(`/splits/${splitId}/confirmations`, { confirm: Boolean(confirm) }, {
    idempotent: true,
    idempotencySignature: `split-confirm ${splitId} ${confirm}`
  })
}
