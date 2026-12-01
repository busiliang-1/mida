import { del, get, patch, post, put } from './request'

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

// ---------------- 群聊管理 ----------------
// 建群者为群主；拉人任何成员可做，踢人/改名/解散仅群主。
export function createGroupSession({ name, memberIds }) {
  return post('/sessions/groups', { name, memberIds }, {
    idempotent: true,
    idempotencySignature: `group-create ${name} ${memberIds.join(',')}`
  })
}

export function addGroupMembers(sessionId, userIds) {
  return post(`/sessions/${sessionId}/members`, { userIds }, {
    idempotent: true,
    idempotencySignature: `group-add ${sessionId} ${userIds.join(',')}`
  })
}

export function removeGroupMember(sessionId, userId) {
  return del(`/sessions/${sessionId}/members/${userId}`)
}

export function renameGroup(sessionId, name) {
  return put(`/sessions/${sessionId}`, { name })
}

export function quitGroup(sessionId) {
  return post(`/sessions/${sessionId}/quit`, {}, {
    idempotent: true,
    idempotencySignature: `group-quit ${sessionId}`
  })
}

export function dissolveGroup(sessionId) {
  return del(`/sessions/${sessionId}`)
}
