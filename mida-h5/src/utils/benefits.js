/**
 * 会员权益的中文名映射（借前端乙 memberPackage.ts 的那张表）。
 *
 * 后端 ProfileVO.benefits / PackageVO 的权益都是 Map<String, ...>，
 * 键是 publish_daily_limit 这类英文标识，直接打到界面上很难看，统一在这里翻。
 */

export const BENEFIT_LABELS = {
  publish_daily_limit: '每日发布次数',
  feed_weight: '动态曝光权重',
  split_fee_free: '免交易手续费',
  goods_top: '闲置置顶'
}

export function benefitLabelOf(key) {
  return BENEFIT_LABELS[key] || key
}

/** 不生效（false / 空）的权益不展示；布尔 true 只显示名字，其余带上数值 */
export function benefitTextOf(key, value) {
  const label = benefitLabelOf(key)
  if (value === false || value === null || value === undefined || value === '') return ''
  if (value === true) return label
  return `${label} ${value}`
}

/** 整张权益表 → 可直接渲染的文字数组，兼容 Map 与字符串数组两种返回 */
export function toBenefitTexts(value) {
  if (Array.isArray(value)) return value.map(String)
  if (value && typeof value === 'object') {
    return Object.entries(value)
      .map(([key, v]) => benefitTextOf(key, v))
      .filter(Boolean)
  }
  return []
}
