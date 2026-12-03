import { del, get, post } from './request'

// 接口文档没有单独的好友接口：好友（搭子）= 双向匹配，
// 列表复用 GET /matches，添加复用 POST /matches/swipes（action=1 喜欢）。
export function listFriends({ cursor, size = 20 } = {}) {
  return get('/matches', { cursor, size })
}

export function addFriend(targetId) {
  return post(
    '/matches/swipes',
    { targetId: String(targetId), action: 1 },
    { idempotent: true, idempotencySignature: `add-friend ${targetId}` }
  )
}

/** 别人加我为搭子、我还没处理的申请 */
export function listFriendRequests() {
  return get('/matches/requests')
}

/** 我发出去的搭子申请、对方还没回应（交友页"等待回应"） */
export function listSentFriendRequests() {
  return get('/matches/requests/sent')
}

/** 同意申请：后端补双向关系并开好会话，直接能聊 */
export function acceptFriendRequest(requesterId) {
  return post(`/matches/requests/${requesterId}/accept`, {}, { idempotent: true, idempotencySignature: `accept-friend ${requesterId}` })
}

export function rejectFriendRequest(requesterId) {
  return post(`/matches/requests/${requesterId}/reject`, {})
}

/**
 * 删除搭子。后端契约暂未提供删除关系接口，这里按 REST 习惯先行实现，
 * 真实环境返回 404/405 时页面会提示失败，不会静默假装成功。
 */
export function deleteFriend(targetId) {
  return del(`/matches/${targetId}`)
}
