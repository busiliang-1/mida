import { del, get, patch, post, put } from './request'

export function createDemand(payload) {
  return post('/demands', payload, {
    idempotent: true,
    idempotencySignature: `demand ${payload.title} ${payload.startTime}`
  })
}

/** 发起者修改需求（已成团后不可改） */
export function updateDemand(demandId, payload) {
  return put(`/demands/${demandId}`, payload, {
    idempotent: true,
    idempotencySignature: `demand-update ${demandId} ${JSON.stringify(payload)}`
  })
}

/** 发起者删除需求 */
export function deleteDemand(demandId) {
  return del(`/demands/${demandId}`, {}, {
    idempotent: true,
    idempotencySignature: `demand-delete ${demandId}`
  })
}

/** 拼单进度（发起者/参与者都可看） */
export function getDemandProgress(demandId) {
  return get(`/demands/${demandId}/progress`)
}

export function pageDemands({ cityCode, activityType, cursor, size = 10, status = 2 } = {}) {
  return get('/demands', { cityCode, activityType, cursor, size, status })
}

export function getDemand(demandId) {
  return get(`/demands/${demandId}`)
}

export function signupDemand(demandId, { message } = {}) {
  return post(`/demands/${demandId}/signups`, { message }, { idempotent: true })
}

export function auditSignup(demandId, signupId, action) {
  return patch(`/demands/${demandId}/signups/${signupId}`, { action }, {
    idempotent: true,
    idempotencySignature: `signup-audit ${demandId} ${signupId} ${action}`
  })
}

export function listSignups(demandId, { cursor, size = 10 } = {}) {
  return get(`/demands/${demandId}/signups`, { cursor, size })
}

export function formDemand(demandId) {
  return post(`/demands/${demandId}/formation`, {}, { idempotent: true })
}

export function quitDemand(demandId) {
  return del(`/demands/${demandId}/participation`, {}, {
    idempotent: true,
    idempotencySignature: `demand-quit ${demandId}`
  })
}
