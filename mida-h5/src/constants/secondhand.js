export const SECONDHAND_CATEGORIES = ['教材', '数码', '生活', '运动', '其他']

export const SECONDHAND_CONDITIONS = ['全新', '九成新', '七成新', '有使用痕迹']

export const SECONDHAND_ITEM_STATUS = {
  1: '在售',
  2: '已售出',
  3: '已下架'
}

export const SECONDHAND_ITEM_STATUS_COLOR = {
  1: '#00b42a',
  2: '#86909c',
  3: '#ff7d00'
}

export const SECONDHAND_ORDER_STATUS = {
  1: '待付款',
  2: '待发货',
  3: '待收货',
  4: '已完成',
  5: '已取消'
}

export const SECONDHAND_ORDER_STATUS_COLOR = {
  1: '#ff7d00',
  2: '#165dff',
  3: '#722ed1',
  4: '#00b42a',
  5: '#86909c'
}

const CATEGORY_THEMES = {
  教材: { color: '#3b5bdb', background: '#edf2ff', icon: 'bookmark-o' },
  数码: { color: '#0b7285', background: '#e3fafc', icon: 'phone-o' },
  生活: { color: '#a15c00', background: '#fff4e6', icon: 'home-o' },
  运动: { color: '#e8590c', background: '#fff0e6', icon: 'fire-o' },
  其他: { color: '#5f3dc4', background: '#f3f0ff', icon: 'apps-o' }
}

export function categoryTheme(category) {
  return CATEGORY_THEMES[category] || CATEGORY_THEMES['其他']
}

export function itemStatusColor(status) {
  return SECONDHAND_ITEM_STATUS_COLOR[Number(status)] || '#86909c'
}

export function orderStatusColor(status) {
  return SECONDHAND_ORDER_STATUS_COLOR[Number(status)] || '#86909c'
}
