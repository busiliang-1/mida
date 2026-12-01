const STORAGE_KEY = 'mida_friend_requests_v1'

export function loadFriendRequests() {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    const rows = raw ? JSON.parse(raw) : []
    return Array.isArray(rows) ? rows : []
  } catch (e) {
    return []
  }
}

function save(rows) {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(rows))
  } catch (e) {
    // 本地存储不可用时忽略，仅影响“已发送”标记
  }
}

export function addFriendRequest(user) {
  const rows = loadFriendRequests()
  const userId = String(user.userId || '')
  if (!userId || rows.some((item) => String(item.userId) === userId)) return rows
  const next = [
    { userId, nickname: user.nickname || '', createdAt: new Date().toISOString() },
    ...rows
  ]
  save(next)
  return next
}

export function clearFriendRequest(userId) {
  const rows = loadFriendRequests().filter((item) => String(item.userId) !== String(userId))
  save(rows)
  return rows
}
