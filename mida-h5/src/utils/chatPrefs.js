// 会话级偏好：置顶 / 免打扰 / 清空时间点。
// 后端契约里没有会话设置接口，这些只在本地生效（换设备不同步），
// 所以存储结构和 localChat 保持一致：localStorage + JSON，读失败一律回默认值。
const KEY = 'mida:chat-prefs:v1'

const DEFAULTS = { pinned: false, muted: false, clearedAt: '', hiddenAt: 0 }

function readAll() {
  try {
    const raw = localStorage.getItem(KEY)
    if (!raw) return {}
    const value = JSON.parse(raw)
    return value && typeof value === 'object' ? value : {}
  } catch (e) {
    return {}
  }
}

function writeAll(value) {
  try {
    localStorage.setItem(KEY, JSON.stringify(value))
  } catch (e) {
    // 存满也不影响当次交互
  }
}

function pad(value) {
  return String(value).padStart(2, '0')
}

/** 与消息 createdAt 同格式，方便直接字符串比较 */
export function nowText(date = new Date()) {
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`
}

export function getPrefs(sessionId) {
  const id = String(sessionId || '')
  if (!id) return { ...DEFAULTS }
  const row = readAll()[id]
  return { ...DEFAULTS, ...(row && typeof row === 'object' ? row : {}) }
}

export function setPrefs(sessionId, patch = {}) {
  const id = String(sessionId || '')
  if (!id) return { ...DEFAULTS }
  const all = readAll()
  const next = { ...DEFAULTS, ...(all[id] || {}), ...patch }
  all[id] = next
  writeAll(all)
  return next
}

export function isPinned(sessionId) {
  return getPrefs(sessionId).pinned === true
}

export function isMuted(sessionId) {
  return getPrefs(sessionId).muted === true
}

/**
 * 清空聊天记录：只记一个时间点，之后列表与聊天页过滤早于它的消息。
 * 不做物理删除，避免"清空后连对方新消息也不显示"的歧义。
 */
export function clearHistory(sessionId) {
  return setPrefs(sessionId, { clearedAt: nowText() })
}

export function clearedAtOf(sessionId) {
  return getPrefs(sessionId).clearedAt || ''
}

/** 从消息列表删除：只记一个本地的删除时间点，不动会话和聊天记录。 */
export function hideSession(sessionId) {
  return setPrefs(sessionId, { hiddenAt: Date.now() })
}

export function hiddenAtOf(sessionId) {
  return Number(getPrefs(sessionId).hiddenAt) || 0
}

export function isHiddenSession(sessionId, lastActiveAt) {
  const hiddenAt = hiddenAtOf(sessionId)
  if (!hiddenAt) return false
  const activeAt = Number(lastActiveAt) || 0
  // 删除后又有新消息，时间晚于删除点，就让会话重新出现
  return activeAt <= hiddenAt
}

/** 消息是否被本地清空挡掉（createdAt 早于清空时间点） */
export function isClearedOut(sessionId, createdAt) {
  const clearedAt = clearedAtOf(sessionId)
  if (!clearedAt || !createdAt) return false
  return String(createdAt) < String(clearedAt)
}

/** 按容器 id 批量拿置顶状态，供列表排序用，避免每行都 JSON.parse */
export function pinnedMap(sessionIds = []) {
  const all = readAll()
  const map = {}
  sessionIds.forEach((id) => {
    map[String(id)] = all[String(id)]?.pinned === true
  })
  return map
}

export function mutedMap(sessionIds = []) {
  const all = readAll()
  const map = {}
  sessionIds.forEach((id) => {
    map[String(id)] = all[String(id)]?.muted === true
  })
  return map
}

export function resetPrefs(sessionId) {
  const id = String(sessionId || '')
  if (!id) return
  const all = readAll()
  delete all[id]
  writeAll(all)
}
