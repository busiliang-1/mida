import { showToast } from 'vant'

/**
 * 支付密码类错误（未设置 5002 / 密码错 5003 / 已冻结 5006）由支付弹窗就地展示，
 * 页面再弹一次 toast 会盖在密码框上，所以这几种统一不弹。
 */
const INLINE_CODES = new Set([5002, 5003, 5006])

export function toastPayFailure(error, fallback = '支付失败，请稍后重试') {
  const code = Number(error?.code)
  if (INLINE_CODES.has(code)) return
  showToast(error?.message || fallback)
}
