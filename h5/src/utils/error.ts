// 错误码集中映射（禁止自拼文案），口径见 接口与测试速查.md §2
import { showToast } from 'vant'

export class ApiError extends Error {
  code: number
  traceId?: string
  /** 2001 重复请求：按成功处理，业务可忽略 */
  isDuplicate = false
  /** 1003 认证等级不足：引导升级（如卖二手需 L3） */
  isAuthInsufficient = false
  /** 1002 未登录/令牌过期 */
  isUnauthorized = false

  constructor(code: number, message: string, traceId?: string) {
    super(message)
    // 实测复核 P1-2：后端未登录返回 HTTP 200 + body.code=401（契约约定 1002）。
    // 在错误对象层归一为 1002，让 isUnauthorized / 文案 / 后续跳登录判断口径一致，
    // 与前端甲 request.js 的 status===401 || code===1002 兼容逻辑对齐。
    this.code = code === 401 ? 1002 : code
    this.traceId = traceId
    this.isDuplicate = this.code === 2001
    this.isAuthInsufficient = this.code === 1003
    this.isUnauthorized = this.code === 1002
  }
}

const MESSAGES: Record<number, string> = {
  0: '成功',
  1001: '参数有误，请检查后重试',
  1002: '请先登录',
  1003: '当前认证等级不足，请先完成升级',
  1004: '无权进行该操作',
  2001: '重复请求，已按首次结果处理',
  2002: '当前状态不允许该操作，请刷新后重试',
  3001: '余额不足',
  3002: '超出限额或频次限制',
  3003: '操作被风控拦截，如有疑问请申诉',
  4001: '内容命中审核规则，请修改后重试',
  5001: '服务暂时不可用，请稍后重试',
}

export function messageOf(code: number, fallback?: string): string {
  return MESSAGES[code] ?? fallback ?? `请求失败（${code}）`
}

/** 统一错误提示；2001 静默处理（重复请求视为成功），其余 toast */
export function toastError(err: unknown): void {
  if (err instanceof ApiError) {
    if (err.isDuplicate) return
    showToast(messageOf(err.code, err.message))
    return
  }
  showToast('网络异常，请稍后重试')
}
