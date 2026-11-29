const STORAGE_PREFIX = 'mida_idem:'

function randomKey() {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID()
  }
  return `idem-${Date.now()}-${Math.random().toString(16).slice(2, 10)}`
}

export function signRequest(method, url, data) {
  const body = data ? JSON.stringify(data) : ''
  return `${method.toUpperCase()} ${url} ${body}`
}

export function takeIdempotencyKey(signature) {
  const storageKey = STORAGE_PREFIX + signature
  const cached = sessionStorage.getItem(storageKey)
  if (cached) return cached
  const created = randomKey()
  sessionStorage.setItem(storageKey, created)
  return created
}

export function dropIdempotencyKey(signatureOrKey) {
  if (!signatureOrKey) return
  const direct = STORAGE_PREFIX + signatureOrKey
  if (sessionStorage.getItem(direct)) {
    sessionStorage.removeItem(direct)
    return
  }
  for (let i = sessionStorage.length - 1; i >= 0; i -= 1) {
    const key = sessionStorage.key(i)
    if (key && key.startsWith(STORAGE_PREFIX) && sessionStorage.getItem(key) === signatureOrKey) {
      sessionStorage.removeItem(key)
      return
    }
  }
}

export function clearAllIdempotencyKeys() {
  for (let i = sessionStorage.length - 1; i >= 0; i -= 1) {
    const key = sessionStorage.key(i)
    if (key && key.startsWith(STORAGE_PREFIX)) sessionStorage.removeItem(key)
  }
}
