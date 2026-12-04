// 会员套餐字段兼容：后端 PackageVO 用 months + Map<string,string> 权益，
// 页面与写接口沿用 durationMonth + string[]，在这里统一转换。
export const BENEFIT_LABELS: Record<string, string> = {
  publish_daily_limit: '每日发布次数',
  feed_weight: '动态曝光权重',
  split_fee_free: '免交易手续费',
  goods_top: '闲置置顶',
}

export function toBenefitTexts(value: unknown): string[] {
  if (Array.isArray(value)) return value.map(String)
  if (value && typeof value === 'object') {
    return Object.entries(value).map(([key, v]) => `${BENEFIT_LABELS[key] ?? key} ${v}`)
  }
  return []
}
