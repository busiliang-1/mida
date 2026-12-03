import { createSession } from '@/api/im'

/** 后端用户/会话 ID 都是 15 位以上的雪花号 */
export function isNumericId(value) {
  return /^\d{15,}$/.test(String(value ?? '').trim())
}

/**
 * 拿到和某个用户真正可用的会话 ID：已有就用，没有就让后端建/复用一条。
 * 不再悄悄退回 localStorage 本地会话——本地会话只有自己看得到，对方永远收不到。
 */
export async function resolveChatSessionId({ userId, sessionId } = {}) {
  if (isNumericId(sessionId)) {
    return String(sessionId).trim()
  }
  if (!isNumericId(userId)) {
    throw new Error('对方账号异常，暂时没法发消息')
  }
  const data = await createSession({ targetId: String(userId).trim() })
  const realSessionId = data?.sessionId || data?.id
  if (!isNumericId(realSessionId)) {
    throw new Error('会话创建失败，请稍后再试')
  }
  return String(realSessionId).trim()
}

/** 打开聊天页的路径 */
export async function resolveChatPath(options) {
  const sessionId = await resolveChatSessionId(options)
  return `/chat/${sessionId}`
}

/** 把常见失败翻译成人话，尤其是等级不够 */
export function chatErrorMessage(error) {
  const message = String(error?.message || '')
  if (message.includes('L2') || message.includes('实名') || message.includes('等级')) {
    return '聊天需要 L2 实名认证'
  }
  return message || '发起聊天失败，请稍后再试'
}
