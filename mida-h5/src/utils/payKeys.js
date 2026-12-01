/**
 * 支付密码键盘的纯逻辑：按一个键之后密码变成什么、是否该自动提交。
 * 弹窗只做渲染，输入规则集中在这里方便单测（含"输满 6 位自动提交"）。
 */

export const PAY_PASSWORD_LENGTH = 6

/**
 * @param {string} current 当前已输入的密码
 * @param {{ label?: string, fn?: string }} key 按下的键
 * @param {number} length 密码长度
 * @returns {{ value: string, submitted: boolean }}
 */
export function applyKey(current, key, length = PAY_PASSWORD_LENGTH) {
  const value = String(current || '')
  if (!key || key.fn === 'backspace') {
    return { value: value.slice(0, -1), submitted: false }
  }
  if (!key.label || value.length >= length) {
    return { value, submitted: false }
  }
  const next = value + String(key.label).slice(0, 1)
  return { value: next, submitted: next.length >= length }
}

/** 密文回显：未开启"显示密码"时一律显示圆点 */
export function displayChar(char, revealed) {
  if (!char) return ''
  return revealed ? String(char) : '•'
}
