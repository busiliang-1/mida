// 与后端 MemberPackageEnum 对齐：packageId 1/2/3、名称/价格/月数一律以后端为准。
// planId/days/originalPrice 仅用于前端甲 Mock 种子的内部状态流转，不提交给后端。
export const MEMBER_PLANS = [
  {
    planId: 'monthly',
    packageId: 1,
    name: '基础会员',
    days: 30,
    months: 1,
    price: 9.9,
    originalPrice: 9.9,
    unit: '约 0.33 元/天',
    tag: ''
  },
  {
    planId: 'quarterly',
    packageId: 2,
    name: '进阶会员',
    days: 90,
    months: 3,
    price: 25.9,
    originalPrice: 25.9,
    unit: '约 0.29 元/天',
    tag: '最受欢迎'
  },
  {
    planId: 'annual',
    packageId: 3,
    name: '年度会员',
    days: 365,
    months: 12,
    price: 88,
    originalPrice: 88,
    unit: '约 0.24 元/天',
    tag: ''
  }
]

export const MEMBER_BENEFITS = [
  { icon: 'location-o', title: '优先曝光', desc: '发布的需求优先展示在广场前列' },
  { icon: 'friends-o', title: '搭子推荐 +10', desc: '每天多看 10 位匹配度高的搭子' },
  { icon: 'balance-pay', title: '转账额度提升', desc: '单日转账额度提升到 20,000 元' },
  { icon: 'shield-o', title: '专属会员标识', desc: '个人主页展示会员身份标签' }
]

export const MEMBER_STATUS = {
  0: '未开通',
  1: '生效中',
  2: '已过期'
}

export function findPlan(planId) {
  return MEMBER_PLANS.find((item) => item.planId === planId) || null
}

export function parseDateTime(value) {
  if (!value) return null
  if (value instanceof Date) return Number.isNaN(value.getTime()) ? null : value
  const date = new Date(String(value).replace(/-/g, '/'))
  return Number.isNaN(date.getTime()) ? null : date
}

export function daysBetween(from, to) {
  const start = parseDateTime(from)
  const end = parseDateTime(to)
  if (!start || !end) return 0
  return Math.max(0, Math.ceil((end.getTime() - start.getTime()) / 86400000))
}

export function memberDaysLeft(expireAt) {
  if (!expireAt) return 0
  return daysBetween(new Date(), expireAt)
}

export function memberStatusText(membership) {
  if (!membership || Number(membership.status) !== 1) {
    return Number(membership?.status) === 2 ? '已过期' : '未开通'
  }
  const left = memberDaysLeft(membership.expireAt)
  if (left <= 0) return '已过期'
  return `${membership.planName || '会员'} · 剩 ${left} 天`
}
