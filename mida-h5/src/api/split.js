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

/**
 * 确认/拒绝分摊。
 * confirm=true 时后端会当场用支付密码把"我这一份"转给发起人，
 * 所以 payPassword 必须一起带上（拒绝不需要，发起人也不扣款）。
 */
export function confirmSplit(splitId, confirm, payPassword) {
  return post(`/splits/${splitId}/confirmations`, {
    confirm: Boolean(confirm),
    payPassword: confirm ? payPassword : undefined
  }, {
    idempotent: true,
    idempotencySignature: `split-confirm ${splitId} ${confirm}`
  })
}
