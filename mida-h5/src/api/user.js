import { get } from './request'

/**
 * 信用分详情：分数 / 等级 / 到下一等级还差多少 / 变动明细（游标分页） / 加减分规则。
 * 对应后端 GET /users/credit，返回 CreditService.CreditDetail。
 */
export function getCreditDetail({ cursor, size = 20 } = {}) {
  return get('/users/credit', { cursor, size })
}

/** 按昵称或用户 ID 搜人（信用分页里"找搭子"入口以后也能复用） */
export function searchUsers({ keyword, cursor, size = 20 } = {}) {
  return get('/users/search', { keyword, cursor, size })
}

/** 我关注的人，游标分页，返回 UserBriefPageVO */
export function listFollowing({ cursor, size = 20 } = {}) {
  return get('/users/following', { cursor, size })
}

/** 关注我的人，游标分页，返回 UserBriefPageVO */
export function listFollowers({ cursor, size = 20 } = {}) {
  return get('/users/followers', { cursor, size })
}
