import { del, get, patch, post } from './request'

export function createDemand(payload) {
  return post('/demands', payload, {
    idempotent: true,
    idempotencySignature: `demand ${payload.title} ${payload.startTime}`
  })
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
