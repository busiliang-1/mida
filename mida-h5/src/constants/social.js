export const FEED_TYPES = [
  { value: 'recommend', label: '推荐' },
  { value: 'follow', label: '关注' },
  { value: 'school', label: '同校' }
]

export const POST_AUDIT_STATUS = {
  0: '审核中',
  1: '已通过',
  2: '未通过'
}

export const SPLIT_STATUS = {
  0: '待填总额',
  1: '待成员确认',
  2: '确认中',
  3: '已完成',
  4: '已取消'
}

export const SPLIT_STATUS_COLOR = {
  0: '#b76e00',
  1: '#2f6fed',
  2: '#ff7a45',
  3: '#0f9f6e',
  4: '#86909c'
}

export const VALUE_ADDED_TYPES = [
  {
    type: 1,
    name: '需求置顶',
    price: '6.00',
    desc: '发布的需求在广场优先展示，适合临时找人',
    icon: 'upgrade',
    color: '#f4511e',
    background: '#fff1e9'
  },
  {
    type: 2,
    name: '搭子曝光',
    price: '12.00',
    desc: '把需求或闲置推给更多同城用户，曝光量更高',
    icon: 'fire-o',
    color: '#7a4bcf',
    background: '#f5efff'
  }
]

export const COVER_THEMES = [
  { key: 'theme:sunset', name: '落日橙', background: 'linear-gradient(135deg, #ff9a6b 0%, #ff7a45 46%, #f4511e 100%)', ink: '#8f3d16' },
  { key: 'theme:mint', name: '薄荷绿', background: 'linear-gradient(135deg, #7dd3b0 0%, #2bb98b 46%, #0f8f6a 100%)', ink: '#0b5c45' },
  { key: 'theme:night', name: '夜航蓝', background: 'linear-gradient(135deg, #6b8cff 0%, #3d5afe 46%, #1f3bc4 100%)', ink: '#172a87' },
  { key: 'theme:paper', name: '素纸白', background: 'linear-gradient(135deg, #f6f1e7 0%, #e8ddc8 46%, #d8c7a7 100%)', ink: '#6f5b36' }
]

export function parsePostTime(value) {
  if (!value) return null
  if (value instanceof Date) return Number.isNaN(value.getTime()) ? null : value
  const text = String(value).replace(/-/g, '/').replace('T', ' ')
  const date = new Date(text)
  return Number.isNaN(date.getTime()) ? null : date
}

export function formatPostTime(value) {
  const date = parsePostTime(value)
  if (!date) return ''
  const now = new Date()
  const diff = now.getTime() - date.getTime()
  if (diff < 60 * 1000) return '刚刚'
  if (diff < 60 * 60 * 1000) return `${Math.floor(diff / (60 * 1000))} 分钟前`
  if (diff < 24 * 60 * 60 * 1000) return `${Math.floor(diff / (60 * 60 * 1000))} 小时前`
  if (diff < 7 * 24 * 60 * 60 * 1000) return `${Math.floor(diff / (24 * 60 * 60 * 1000))} 天前`
  const pad = (number) => String(number).padStart(2, '0')
  return `${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}`
}

export function splitStatusText(status) {
  return SPLIT_STATUS[Number(status)] || '未知状态'
}

export function splitStatusColor(status) {
  return SPLIT_STATUS_COLOR[Number(status)] || '#86909c'
}

export function postAuditText(status) {
  return POST_AUDIT_STATUS[Number(status)] || ''
}

export function coverThemeOf(key) {
  return COVER_THEMES.find((item) => item.key === key) || COVER_THEMES[0]
}

/**
 * 主页模块顺序：后端 modulesJson 有两种写法，
 * ① {modules:['posts','goods'], order:[...]}（后端默认）
 * ② {posts:false, goods:true}（编辑端提交的布尔开关）
 * 两种都要认，否则第二种会被当成默认顺序
 */
export function homepageOrderOf(config) {
  const json = config?.modulesJson
  const obj = json && typeof json === 'object' ? json : {}
  const order = Array.isArray(obj.order) && obj.order.length ? obj.order.map(String) : null
  if (order) return order[0] === 'goods' ? 'goods-first' : 'posts-first'
  const modules = Array.isArray(obj.modules) ? obj.modules.map(String) : []
  if (modules.length) return modules[0] === 'goods' ? 'goods-first' : 'posts-first'
  if (obj.posts === false && obj.goods !== false) return 'goods-first'
  return 'posts-first'
}

export function orderModules(value) {
  return value === 'goods-first' ? ['goods', 'posts'] : ['posts', 'goods']
}

export function buildCommentThreads(comments = []) {
  const items = comments.map((item) => ({ ...item, replies: [] }))
  const byId = new Map(items.map((item) => [String(item.commentId), item]))
  const roots = []
  items.forEach((item) => {
    const parentId = item.parentId == null ? '' : String(item.parentId)
    if (parentId && byId.has(parentId)) {
      byId.get(parentId).replies.push(item)
    } else {
      roots.push(item)
    }
  })
  return roots
}
