/**
 * 实名要素的校验与脱敏。放在这里是为了能单测，
 * 页面只负责取值和提示，不再各写一份正则。
 */

/** 姓名：2-10 个汉字（少数民族姓名允许间隔号），不能含字母、数字、符号 */
export function isValidRealName(name) {
  return /^[\u4e00-\u9fa5·]{2,10}$/.test(String(name || '').trim())
}

/** 身份证号：18 位，最后一位可以是 X */
export function isValidIdCard(idCard) {
  return /^\d{17}[\dXx]$/.test(String(idCard || '').trim())
}

/** 姓名脱敏：张三 → 张*，欧阳娜娜 → 欧*** */
export function maskRealName(name) {
  const value = String(name || '').trim()
  if (!value) return ''
  if (value.length === 1) return value
  return value[0] + '*'.repeat(value.length - 1)
}

/** 证件号脱敏：保留前 6 后 4，中间打码 */
export function maskIdCard(idCard) {
  const value = String(idCard || '').trim().toUpperCase()
  if (!value) return ''
  if (value.length <= 10) return value[0] + '*'.repeat(Math.max(0, value.length - 1))
  return value.slice(0, 6) + '*'.repeat(value.length - 10) + value.slice(-4)
}
