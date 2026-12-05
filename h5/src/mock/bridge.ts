// Mock 适配层：把前端甲的 Mock 数据转成前端乙的组件结构。
// 业务代码与接口层完全不感知 Mock；关掉 VITE_MOCK 即回到真实接口。
import { handleMock } from './handler'
import { MEMBER_PLANS } from '@/constants/membership'
import { toBenefitTexts } from '@/utils/memberPackage'

type AnyObj = Record<string, any>

/** 我方路径 → 前端甲 Mock 支持的路径 */
const PATH_ALIAS: Record<string, string> = {
  '/member-packages': '/membership',
  '/member-orders': '/membership/orders',
  '/value-added-orders': '/payments',
}

function parseBody(config: AnyObj): AnyObj {
  let body = config.data ?? config.body
  if (typeof body === 'string' && body) {
    try { body = JSON.parse(body) } catch { body = {} }
  }
  return body && typeof body === 'object' ? body : {}
}

function aliasUrl(url: string): string {
  const clean = String(url || '').split('?')[0]
  if (PATH_ALIAS[clean]) return clean
  // 我方 /orders/{no} → 前端甲 /payments 的状态查询（Mock 里 payments 支持 GET）
  if (/^\/orders\//.test(clean)) return '/payments'
  return clean
}

const pad = (v: number) => String(v).padStart(2, '0')
function toDateTime(v: any): string {
  if (!v) return ''
  if (typeof v === 'string' && !/^\d+$/.test(v)) return v
  const d = new Date(Number(v))
  if (Number.isNaN(d.getTime())) return String(v)
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`
}

/** 前端甲 userCard → 我方 authorName/authorAvatar */
function authorOf(state: AnyObj, userId: string): { name: string; avatar: string } {
  const id = String(userId || '')
  const me = state.user || {}
  if (id === String(me.userId)) return { name: me.nickname || '', avatar: me.avatarUrl || '' }
  const peer = (state.peers || []).find((p: AnyObj) => String(p.userId) === id)
  return { name: peer?.nickname || `用户 ${id}`, avatar: peer?.avatarUrl || '' }
}

/** 前端甲 postVO → 我方 FeedItem */
function toFeedItem(state: AnyObj, item: AnyObj): AnyObj {
  const author = authorOf(state, item.userId)
  return {
    postId: String(item.postId || ''),
    authorId: String(item.userId || ''),
    authorName: item.authorName || author.name,
    authorAvatar: item.authorAvatar || author.avatar || undefined,
    content: item.content || '',
    images: Array.isArray(item.images) ? item.images : [],
    likeCount: Number(item.likeCount || 0),
    commentCount: Number(item.commentCount || 0),
    collectCount: Number(item.collectCount || 0),
    liked: Boolean(item.liked),
    collected: Boolean(item.collected),
    auditStatus: Number(item.auditStatus ?? 1),
    createdAt: toDateTime(item.createdAt || item.createTime),
  }
}

/** 前端甲 comment → 我方 CommentItem */
function toComment(item: AnyObj): AnyObj {
  return {
    commentId: String(item.commentId || item.id || ''),
    userId: String(item.userId || ''),
    userName: item.userName || item.nickname || '',
    userAvatar: item.userAvatar || undefined,
    content: item.content || '',
    parentId: item.parentId ? String(item.parentId) : undefined,
    auditStatus: Number(item.auditStatus ?? 1),
    createdAt: toDateTime(item.createdAt || item.createTime),
  }
}

/** 前端甲 goodsVO → 我方 GoodsItem（status: 他 1在售/2已售/3下架 → 我 0在售/1锁定/2完成/3下架） */
function toGoodsItem(item: AnyObj): AnyObj {
  let status = Number(item.status ?? 1)
  if (status === 1) status = 0
  else if (status === 2) status = 2
  const images = Array.isArray(item.images) ? item.images : item.imageUrl ? [item.imageUrl] : []
  return {
    goodsId: String(item.goodsId || item.itemId || ''),
    title: item.title || '',
    category: item.category || '',
    price: String(item.price ?? '0'),
    cover: item.cover || images[0] || '',
    description: item.description || '',
    sellerId: String(item.sellerId || ''),
    sellerName: item.sellerName || '',
    sellerAuthLevel: Number(item.sellerAuthLevel || 0),
    status,
    createdAt: toDateTime(item.createdAt || item.createTime),
  }
}

/** 后端 PackageVO / 前端甲 Mock 套餐 → 我方 MemberPackage（packageId 统一为整数） */
function toPackage(item: AnyObj): AnyObj {
  const days = Number(item.days || 30)
  return {
    packageId: Number(item.packageId ?? MEMBER_PLANS.find((p: AnyObj) => p.planId === item.planId)?.packageId ?? 1),
    name: item.name || '',
    durationMonth: Number(item.months ?? item.durationMonth ?? Math.round(days / 30)),
    price: String(item.price ?? '0'),
    benefits: toBenefitTexts(item.benefits),
  }
}

/** 前端甲 goodsOrder → 后端 OrderVO 字段（不含标题/封面，前端按 goodsId 补查商品详情） */
function toOrder(item: AnyObj): AnyObj {
  const raw = Number((item as AnyObj).rawStatus ?? item.status ?? 0)
  return {
    orderId: String(item.orderId || ''),
    orderNo: String(item.orderNo || ''),
    goodsId: String(item.goodsId || item.itemId || ''),
    buyerId: String(item.buyerId || ''),
    sellerId: String(item.sellerId || ''),
    amount: String(item.amount ?? item.price ?? '0'),
    status: raw === 0 ? 0 : raw === 1 ? 1 : 2,
    createTime: toDateTime(item.createTime || item.createdAt),
  }
}

function adaptResponse(data: AnyObj, method: string, originalUrl: string): AnyObj {
  if (!data || typeof data !== 'object' || !('code' in data)) return data
  if (data.code !== 0) return data

  const url = String(originalUrl || '').split('?')[0]
  let d = data.data
  try {
    // 用一份只读快照推导作者名，不改 Mock 状态
    const state = loadStateSnapshot()
    if (url === '/feeds' && d?.list) {
      d = { ...d, list: d.list.map((i: AnyObj) => toFeedItem(state, i)) }
    } else if (/^\/posts\/[^/]+$/.test(url) && method === 'GET') {
      // 前端甲详情返回裸 post，评论在独立 GET /posts/{id}/comments；
      // 我方 getPostDetail 期待 {post, comments}，这里合成。
      const post = d?.post || d
      const postId = String(post?.postId || url.split('/')[2] || '')
      const commentsEnvelope = handleMock({ method: 'GET', url: `/posts/${postId}/comments`, params: { size: 100 } })
      const comments = Array.isArray(commentsEnvelope?.data?.list) ? commentsEnvelope.data.list.map(toComment) : []
      d = { post: toFeedItem(state, post), comments }
    } else if (/^\/posts\/[^/]+\/comments$/.test(url) && method === 'POST' && d?.comment) {
      d = toComment(d.comment)
    } else if (url === '/goods' && d?.list) {
      d = { ...d, list: d.list.map(toGoodsItem) }
    } else if (/^\/goods\/[^/]+$/.test(url) && method === 'GET' && d?.goods) {
      d = { ...d, goods: toGoodsItem(d.goods) }
    } else if (url === '/goods-orders' && d?.list) {
      d = { ...d, list: d.list.map(toOrder) }
    } else if (url === '/membership') {
      // 前端甲的 /membership 返回会员状态；套餐按后端 MemberPackageEnum
      // 从常量注入 {list}（getMemberPackages 同时兼容数组与 {list}）。
      d = { list: MEMBER_PLANS.map(toPackage) }
    } else if (url === '/member-orders' && method === 'POST' && d?.order) {
      // 前端甲下单返回 {order,membership}，我方 #44 只要订单三字段
      d = {
        orderNo: d.order.orderNo,
        amount: String(d.order.amount ?? '0'),
        status: Number(d.order.status ?? 0),
      }
    } else if (url === '/users/profile' && d) {
      d = { ...d, signature: d.signature || '', authLevel: Number(d.authLevel || 1) }
    } else if (/^\/users\/[^/]+\/homepage$/.test(url) && d) {
      const posts = Array.isArray(d.posts) ? d.posts.map((i: AnyObj) => toFeedItem(state, i)) : []
      const goods = Array.isArray(d.goods) ? d.goods.map(toGoodsItem) : []
      d = { ...d, posts, goods }
    }
  } catch {
    // 适配失败时原样返回，至少不让页面白屏
  }
  return { ...data, data: d }
}

// 延迟引入避免循环依赖；state.js 的 loadState 只读，不会写 Mock 状态
import { loadState } from './state'
function loadStateSnapshot(): AnyObj {
  try {
    return loadState()
  } catch {
    return { user: {}, peers: [] }
  }
}

/** 供 mockAdapter 调用：返回适配后的 envelope */
export function handleMockBridged(config: AnyObj): AnyObj {
  const method = String(config.method || 'get').toUpperCase()
  const originalUrl = String(config.url || '')
  const clean = originalUrl.split('?')[0]

  // 套餐列表：前端甲从常量读取、没有对应接口，直接在适配层伪造响应
  if (clean === '/member-packages') {
    return { code: 0, data: { list: MEMBER_PLANS.map(toPackage) }, msg: '' }
  }

  // 会员下单：我方按后端口径传整数 packageId，Mock 内部仍用 planId 找套餐
  if (clean === '/member-orders' && method === 'POST') {
    const body = parseBody(config)
    const plan = MEMBER_PLANS.find((p: AnyObj) => Number(p.packageId) === Number(body.packageId))
      ?? MEMBER_PLANS[0]
    const envelope = handleMock({
      ...config,
      url: '/membership/orders',
      data: { ...body, planId: plan.planId },
    })
    return adaptResponse(envelope, method, originalUrl)
  }

  const url = aliasUrl(originalUrl)
  const envelope = handleMock({ ...config, url })
  return adaptResponse(envelope, method, originalUrl)
}
