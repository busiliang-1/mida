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

/**
 * 删除搭子。后端契约暂未提供删除关系接口，这里按 REST 习惯先行实现，
 * 真实环境返回 404/405 时页面会提示失败，不会静默假装成功。
 */
export function deleteFriend(targetId) {
  return del(`/matches/${targetId}`)
}
