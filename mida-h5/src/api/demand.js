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

/** 广场列表：不传 status，后端默认返回全部公开状态（招募中/已成团/进行中/已结束） */
export function pageDemands({ cityCode, activityType, cursor, size = 10, status } = {}) {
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

/** 我发布的需求：含审核中/已关闭，按发布时间倒序 */
export function listMyDemands({ cursor, size = 10 } = {}) {
  return get('/demands/mine', { cursor, size })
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
