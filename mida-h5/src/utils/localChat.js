// 本地搭子会话：团队后端目前没有创建单聊接口，搭子列表也还是 Mock。
// 这里用 localStorage 把“和某个搭子聊天”做成可演示的本地会话，
// 真实后端会话仍走 /api/v1/sessions，两者在消息页合并展示。
const THREADS_KEY = 'mida:local-chat:threads:v1'
const MESSAGES_KEY = 'mida:local-chat:messages:v1'

function readJson(key, fallback) {
  try {
    const raw = localStorage.getItem(key)
    if (!raw) return fallback
    const value = JSON.parse(raw)
    return value ?? fallback
  } catch (e) {
    return fallback
  }
}

function writeJson(key, value) {
  try {
    localStorage.setItem(key, JSON.stringify(value))
  } catch (e) {
    // 存储满了也不影响页面继续用内存态，只是刷新后丢消息
  }
}

function pad(value) {
  return String(value).padStart(2, '0')
}

function localTime(date = new Date()) {
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`
}

function nicknameOf(friend = {}) {
  return String(friend.nickname || friend.name || `搭子${friend.userId || ''}`)
}

export function isLocalSessionId(sessionId) {
  return String(sessionId || '').startsWith('local-')
}

export function isRealSessionId(sessionId) {
  const id = String(sessionId || '')
  return !isLocalSessionId(id) && /^\d{15,}$/.test(id)
}

export function localSessionIdFor(peerId) {
  return `local-${String(peerId || '').replace(/[^\w-]/g, '')}`
}

function threads() {
  const value = readJson(THREADS_KEY, {})
  return value && typeof value === 'object' ? value : {}
}

function messages() {
  const value = readJson(MESSAGES_KEY, {})
  return value && typeof value === 'object' ? value : {}
}

function saveThreads(value) {
  writeJson(THREADS_KEY, value)
}

function saveMessages(value) {
  writeJson(MESSAGES_KEY, value)
}

export function ensureLocalThread(friend = {}) {
  const userId = String(friend.userId ?? friend.user_id ?? '')
  if (!userId) return null
  const sessionId = localSessionIdFor(userId)
  const all = threads()
  const existing = all[sessionId]
  const now = localTime()
  const nickname = nicknameOf(friend)
  const thread = {
    sessionId,
    local: true,
    type: 1,
    memberCount: 2,
    unreadCount: 0,
    peerId: userId,
    title: nickname,
    target: {
      userId,
      nickname,
      avatarUrl: String(friend.avatarUrl || '')
    },
    authLevel: Number(friend.authLevel || 0),
    lastMessage: existing?.lastMessage || null,
    createdAt: existing?.createdAt || now,
    updatedAt: existing?.lastMessage?.createdAt || existing?.updatedAt || now
  }
  all[sessionId] = thread
  saveThreads(all)
  return thread
}

export function ensureLocalThreads(friends = []) {
  return friends.map((friend) => ensureLocalThread(friend)).filter(Boolean)
}

export function getLocalThread(sessionId) {
  return threads()[String(sessionId || '')] || null
}

export function listLocalThreads() {
  return Object.values(threads())
    .filter((item) => isLocalSessionId(item?.sessionId))
    .sort((a, b) => String(b.updatedAt || '').localeCompare(String(a.updatedAt || '')))
}

export function listLocalMessages(sessionId) {
  const all = messages()[String(sessionId || '')]
  if (!Array.isArray(all)) return []
  return all.slice().sort((a, b) => Number(a.seq || 0) - Number(b.seq || 0))
}

export function appendLocalMessage(sessionId, payload = {}) {
  if (!isLocalSessionId(sessionId)) return null
  const all = messages()
  const rows = Array.isArray(all[sessionId]) ? all[sessionId] : []
  const seq = rows.reduce((max, item) => Math.max(max, Number(item.seq || 0)), 0) + 1
  const createdAt = payload.createdAt || localTime()
  const message = {
    messageId: payload.messageId || `lm-${Date.now()}-${seq}`,
    sessionId,
    seq,
    senderId: String(payload.senderId || ''),
    contentType: Number(payload.contentType || 1),
    content: String(payload.content || ''),
    cardType: payload.cardType ? Number(payload.cardType) : undefined,
    bizNo: payload.bizNo ? String(payload.bizNo) : undefined,
    link: payload.link ? String(payload.link) : undefined,
    shareTitle: payload.shareTitle ? String(payload.shareTitle) : undefined,
    status: 1,
    createdAt
  }
  all[sessionId] = [...rows, message]
  saveMessages(all)

  const threadList = threads()
  const thread = threadList[sessionId]
  if (thread) {
    thread.lastMessage = {
      messageId: message.messageId,
      contentType: message.contentType,
      content: message.content,
      link: message.link,
      createdAt
    }
    thread.updatedAt = createdAt
    saveThreads(threadList)
  }
  return message
}

export function clearLocalChats() {
  try {
    localStorage.removeItem(THREADS_KEY)
    localStorage.removeItem(MESSAGES_KEY)
  } catch (e) {
    // ignore
  }
}

export { localTime }
