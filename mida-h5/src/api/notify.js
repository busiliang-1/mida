import { get, put } from './request'

/** 我的系统通知（游标分页）：举报处置结果、内容下架等平台动作 */
export function listNotifications({ cursor, size = 10 } = {}) {
  return get('/notifications', { cursor, size })
}

export function getUnreadCount() {
  return get('/notifications/unread-count')
}

export function markNotificationRead(id) {
  return put(`/notifications/${id}/read`, {}, { idempotent: false })
}

export function markAllNotificationsRead() {
  return put('/notifications/read-all', {}, { idempotent: false })
}
