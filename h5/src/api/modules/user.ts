// M1 用户资料/认证接口（内容页所需最小集 #5–#9）
import { http } from '@/api/request'
import type { UserProfile, UserCard } from '@/api/types'

/** #5 提交认证（1实名 L2 / 2学校 L3） */
export function submitVerification(body: {
  authType: number
  materialDigest: string
  realName?: string
  idCard?: string
  reportNo?: string
}): Promise<{ recordId: string; verifyResult: number; authLevel: number; expireAt?: string }> {
  return http.post('/auth/verifications', body)
}

/** #6 认证进度 */
export function getVerification(recordId: string): Promise<{
  verifyResult: number
  authLevel: number
  expireAt?: string
}> {
  return http.get(`/auth/verifications/${recordId}`)
}

/** #7 本人资料 */
export function getMyProfile(): Promise<UserProfile> {
  return http.get('/users/profile')
}

/** #8 改资料 */
export function updateMyProfile(body: {
  nickname?: string
  avatarUrl?: string
  signature?: string
}): Promise<{ updated: boolean }> {
  return http.put('/users/profile', body)
}

/** #9 他人名片（脱敏）；空 ID 由请求层统一拦截 */
export function getUserCard(id: string): Promise<UserCard> {
  return http.get(`/users/${String(id ?? '').trim()}/card`)
}
