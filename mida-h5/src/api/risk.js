import { post } from './request'

export function createReport({ targetType, targetId, reason, evidenceRef }) {
  return post('/reports', { targetType, targetId, reason, evidenceRef }, {
    idempotent: true,
    idempotencySignature: `report ${targetType} ${targetId}`
  })
}
