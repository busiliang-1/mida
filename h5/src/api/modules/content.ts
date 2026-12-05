// M5 内容社区接口封装（#49–#57 + #59 举报）
import { http, idemHeaders } from '@/api/request'
import type { CursorPage, FeedItem, PostDetail, HomepageData } from '@/api/types'

/** #49 发图文动态（进审核，需 L2） */
export function publishPost(
  body: {
    content: string
    images?: string[]
    topicId?: number
  },
  idempotencyKey?: string,
): Promise<{ postId: string; auditStatus: number }> {
  return http.post('/posts', body, idemHeaders(idempotencyKey))
}

/** #50 动态详情 + 评论 */
export function getPostDetail(id: string): Promise<PostDetail> {
  return http.get(`/posts/${id}`)
}

/** #51 信息流（双列，游标分页） */
export function getFeeds(params: {
  type?: string
  cursor?: string
  size?: number
}): Promise<CursorPage<FeedItem>> {
  return http.get('/feeds', params)
}

/** #52 点赞 / 取消（DELETE） */
export function likePost(id: string): Promise<{ liked: boolean; likeCount: number }> {
  return http.post(`/posts/${id}/likes`)
}

export function unlikePost(id: string): Promise<{ liked: boolean; likeCount: number }> {
  return http.delete(`/posts/${id}/likes`)
}

/** #53 评论（进审核，需 L2） */
export function addComment(
  id: string,
  body: { content: string; parentId?: string },
  idempotencyKey?: string,
): Promise<{ commentId: string; auditStatus: number }> {
  return http.post(`/posts/${id}/comments`, body, idemHeaders(idempotencyKey))
}

/** #54 收藏 / 取消 */
export function collectPost(id: string): Promise<{ collected: boolean }> {
  return http.post(`/posts/${id}/collects`)
}

/** #55 关注 / 取关 */
export function toggleFollow(id: string): Promise<{ followed: boolean }> {
  return http.post(`/users/${id}/follows`)
}

/** #56 主页渲染数据 */
export function getHomepage(id: string): Promise<HomepageData> {
  return http.get(`/users/${id}/homepage`)
}

/** #57 主页基础配置 */
export function updateHomepageConfig(
  body: {
    coverKey?: string
    signature?: string
    modulesJson?: Record<string, boolean>
  },
  idempotencyKey?: string,
): Promise<{ updated: boolean }> {
  return http.put('/homepages/config', body, idemHeaders(idempotencyKey))
}

/** #59 提交举报（targetType: 1用户 2动态 3会话 4转账 5二手） */
export function submitReport(
  body: {
    targetType: number
    targetId: string
    reason: number
    evidenceRef?: string
  },
  idempotencyKey?: string,
): Promise<{ reportId: string }> {
  return http.post('/reports', body, idemHeaders(idempotencyKey))
}
