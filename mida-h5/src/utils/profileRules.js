export const NICKNAME_MAX = 32
export const SIGNATURE_MAX = 100

export function validateNickname(value) {
  const text = String(value ?? '').trim()
  if (!text) return { ok: false, message: '昵称不能为空' }
  if (text.length > NICKNAME_MAX) {
    return { ok: false, message: `昵称最多 ${NICKNAME_MAX} 个字符` }
  }
  return { ok: true, value: text }
}

export function validateSignature(value) {
  const text = String(value ?? '').trim()
  if (text.length > SIGNATURE_MAX) {
    return { ok: false, message: `签名最多 ${SIGNATURE_MAX} 个字符` }
  }
  return { ok: true, value: text }
}

export function validateAvatarUrl(value) {
  const text = String(value ?? '').trim()
  if (!text) return { ok: true, value: '' }
  if (!/^https?:\/\/\S+$/i.test(text)) {
    return { ok: false, message: '头像地址需以 http:// 或 https:// 开头' }
  }
  return { ok: true, value: text }
}
