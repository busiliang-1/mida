import { del, get, patch, post } from './request'

export function listSessions({ cursor, size = 10 } = {}) {
  return get('/sessions', { cursor, size })
}

export function createSession(payload) {
  return post('/sessions', payload, {
    idempotent: true,
    idempotencySignature: `session ${payload.targetId}`
  })
}

export function getSession(sessionId) {
  return get(`/sessions/${sessionId}`)
}

export function listMessages({ sessionId, cursor, size = 20 } = {}) {
  return get('/messages', { sessionId, cursor, size })
}

export function sendMessage(payload) {
  return post('/messages', payload, {
    idempotent: true,
    idempotencySignature: `message ${payload.sessionId} ${payload.clientMsgId}`
  })
}

export function recallMessage(messageId) {
  return patch(`/messages/${messageId}/recall`, {}, {
    idempotent: true,
    idempotencySignature: `recall ${messageId}`
  })
}

export function getChatCard(cardType, bizNo) {
  return get(`/cards/${cardType}/${bizNo}`)
}

export function addBlacklist(blockedUserId) {
  return post('/blacklists', { blockedUserId }, {
    idempotent: true,
    idempotencySignature: `blacklist-add ${blockedUserId}`
  })
}

export function removeBlacklist(blockedUserId) {
  return del(`/blacklists/${blockedUserId}`, {}, {
    idempotent: true,
    idempotencySignature: `blacklist-del ${blockedUserId}`
  })
}
