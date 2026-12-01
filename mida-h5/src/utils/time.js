/**
 * 后端时间字段有两种形态：ISO 字符串（2026-12-01T10:23:45）和 Jackson 序列化后的
 * 毫秒时间戳（1796...）。页面直接 slice 时间戳会渲染成一串数字，所以统一从这里出。
 */
const pad = (value) => String(value).padStart(2, '0')

export function isEpochValue(value) {
  if (typeof value === 'number') return Number.isFinite(value) && value > 1e11
  return /^\d{11,}$/.test(String(value ?? ''))
}

/** 列表用：MM-DD HH:mm */
export function shortTimeText(value) {
  if (value === null || value === undefined || value === '') return ''
  if (isEpochValue(value)) {
    const date = new Date(Number(value))
    if (Number.isNaN(date.getTime())) return ''
    return `${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}`
  }
  const text = String(value).replace('T', ' ')
  return text.length >= 16 ? text.slice(5, 16) : text
}

/** 明细用：yyyy-MM-dd HH:mm */
export function fullTimeText(value) {
  if (value === null || value === undefined || value === '') return ''
  if (isEpochValue(value)) {
    const date = new Date(Number(value))
    if (Number.isNaN(date.getTime())) return String(value)
    return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} `
      + `${pad(date.getHours())}:${pad(date.getMinutes())}`
  }
  const text = String(value).replace('T', ' ')
  return text.length >= 16 ? text.slice(0, 16) : text
}
