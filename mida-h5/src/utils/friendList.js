export function normalizeMatch(item = {}) {
  const userId = String(item.userId || item.targetId || '')
  return {
    matchId: String(item.matchId || userId),
    userId,
    nickname: item.nickname || item.target?.nickname || (userId ? `搭子${userId.slice(-4)}` : '搭子'),
    avatarUrl: item.avatarUrl || item.target?.avatarUrl || '',
    authLevel: Number(item.authLevel || 0),
    sessionId: String(item.sessionId || ''),
    createdAt: item.createdAt || ''
  }
}

export function filterFriends(list, keyword) {
  const key = String(keyword || '').trim().toLowerCase()
  if (!key) return list
  return list.filter(
    (item) =>
      String(item.nickname || '').toLowerCase().includes(key) ||
      String(item.userId || '').includes(key)
  )
}

export function isFriend(list, userId) {
  return list.some((item) => String(item.userId) === String(userId))
}

export function matchedAtText(value) {
  if (!value) return ''
  return String(value).replace('T', ' ').slice(5, 10)
}
