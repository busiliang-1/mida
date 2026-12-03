import { del, get, post, put } from './request'

// 后端已有、前端暂未做页面的动态 / 帖子 / 关注 / 主页配置接口。
// 先做通 API 层，后续加页面时不用再改 hybrid 适配。
export function listFeeds({ type, cursor, size = 10 } = {}) {
  return get('/feeds', { type, cursor, size })
}

export function createPost(payload) {
  return post('/posts', payload, {
    idempotent: true,
    idempotencySignature: `post ${payload.content || ''}`
  })
}

export function getPost(postId) {
  return get(`/posts/${postId}`)
}

export function listPostComments(postId, { cursor, size = 10 } = {}) {
  return get(`/posts/${postId}/comments`, { cursor, size })
}

export function createPostComment(postId, content, parentId) {
  return post(`/posts/${postId}/comments`, { content, parentId: parentId || null }, {
    idempotent: true,
    idempotencySignature: `post-comment ${postId} ${parentId || 'root'} ${content}`
  })
}

export function deletePostComment(postId, commentId) {
  return del(`/posts/${postId}/comments/${commentId}`)
}

export function likePost(postId) {
  return post(`/posts/${postId}/likes`, {})
}

export function unlikePost(postId) {
  return del(`/posts/${postId}/likes`)
}

export function collectPost(postId) {
  return post(`/posts/${postId}/collects`, {})
}

export function uncollectPost(postId) {
  return del(`/posts/${postId}/collects`)
}

/** 作者本人编辑动态正文 */
export function updatePost(postId, content) {
  return put(`/posts/${postId}`, { content }, {
    idempotent: true,
    idempotencySignature: `post-update ${postId} ${content}`
  })
}

/** 作者本人删除动态（删除后用户端不再可见） */
export function deletePost(postId) {
  return del(`/posts/${postId}`)
}

export function getUserHomepage(userId) {
  return get(`/users/${userId}/homepage`)
}

export function followUser(userId) {
  return post(`/users/${userId}/follows`, {})
}

export function unfollowUser(userId) {
  return del(`/users/${userId}/follows`)
}

export function updateHomepageConfig(payload) {
  return put('/homepages/config', payload, {
    idempotent: true,
    idempotencySignature: `homepage-config ${payload.signature || ''}`
  })
}
