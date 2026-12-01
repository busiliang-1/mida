import { fullTimeText } from './time'

/** 信用分展示规则：分数区间、五档刻度、环形进度都从这里算，页面只负责渲染。 */
export const CREDIT_MIN = 0
export const CREDIT_MAX = 950

export const CREDIT_SEGMENTS = [
  { name: '较差', min: 0, max: 499, color: '#f2b8b3' },
  { name: '中等', min: 500, max: 599, color: '#ffcfa3' },
  { name: '良好', min: 600, max: 649, color: '#ffb27a' },
  { name: '优秀', min: 650, max: 699, color: '#ff9152' },
  { name: '极好', min: 700, max: 950, color: '#f4511e' }
]

/** 后端没下发规则时的兜底，保证"如何提升"区块不空 */
export const FALLBACK_RULES = [
  { code: 'AUTH', name: '完成实名/学校认证', delta: 600, desc: '认证通过后建立基础信用，初始 600 分' },
  { code: 'TRADE_DONE', name: '完成一笔二手交易', delta: 2, desc: '订单状态走到已完成，买卖双方各加 2 分' },
  { code: 'PAY_ON_TIME', name: '按时支付订单', delta: 1, desc: '在支付截止时间内完成付款' },
  { code: 'PAY_FROZEN', name: '支付密码连续错误被冻结', delta: -10, desc: '连续错误 5 次触发冻结，同时扣减信用分' },
  { code: 'ORDER_TIMEOUT', name: '下单后超时未支付', delta: -5, desc: '占用卖家商品却未付款，订单自动关闭' },
  { code: 'REPORT_CONFIRMED', name: '举报被查实（违规内容）', delta: -20, desc: '发布的内容经核实违规并下架' }
]

const RULE_TONES = {
  AUTH: { icon: 'shield-o', bg: '#eef4ff', color: '#2f6fed' },
  TRADE_DONE: { icon: 'shop-o', bg: '#ecfdf3', color: '#0f9f6e' },
  PAY_ON_TIME: { icon: 'clock-o', bg: '#ecfdf3', color: '#0f9f6e' },
  PAY_FROZEN: { icon: 'lock', bg: '#fdeceb', color: '#f04438' },
  ORDER_TIMEOUT: { icon: 'warning-o', bg: '#fff7e6', color: '#b76e00' },
  REPORT_CONFIRMED: { icon: 'label-o', bg: '#fdeceb', color: '#f04438' }
}

export function clampScore(score) {
  const value = Number(score) || 0
  return Math.min(CREDIT_MAX, Math.max(CREDIT_MIN, value))
}

export function segmentOf(score) {
  const value = clampScore(score)
  return CREDIT_SEGMENTS.find((seg) => value >= seg.min && value <= seg.max) || CREDIT_SEGMENTS[0]
}

export function levelNameOf(target) {
  if (target === null || target === undefined || target === '') return ''
  const value = Number(target)
  if (Number.isNaN(value)) return ''
  return CREDIT_SEGMENTS.find((seg) => value >= seg.min && value <= seg.max)?.name || ''
}

/** 环形进度：返回 SVG stroke-dasharray，从 12 点方向顺时针填到当前分数 */
export function ringDashOf(score, radius = 86) {
  const circumference = 2 * Math.PI * radius
  const ratio = clampScore(score) / CREDIT_MAX
  return `${(circumference * ratio).toFixed(1)} ${circumference.toFixed(1)}`
}

/** 加分走品牌橙、扣分走警示红：这里不是行情图，不套红涨绿跌 */
export function deltaTone(delta) {
  const minus = Number(delta) < 0
  return {
    icon: minus ? 'warning-o' : 'passed',
    bg: minus ? '#fdeceb' : '#fff1e9',
    color: minus ? '#f04438' : '#f4511e'
  }
}

export function ruleTone(code) {
  return RULE_TONES[code] || { icon: 'info-o', bg: '#f2f3f5', color: '#86909c' }
}

export function formatDelta(delta) {
  const value = Number(delta) || 0
  return value > 0 ? `+${value}` : `${value}`
}

export function creditTimeText(value) {
  return fullTimeText(value)
}
