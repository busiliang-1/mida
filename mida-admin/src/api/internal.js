import { internalHttp } from './http'

export function getAuditQueue(params) {
  return internalHttp.get('/v1/admin/audit-queues', { params })
}

export function disposeAuditItem({ bizType, bizId, action }) {
  return internalHttp.put(`/v1/admin/audit-queues/${bizId}`, { action }, { params: { type: bizType } })
}
