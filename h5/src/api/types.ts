// 统一类型定义（口径见 接口与测试速查.md）
// 硬规则：所有 Long 主键/外键以 string 序列化，避免前端精度丢失。

/** 后端统一响应包裹：{code, message, traceId, data} */
export interface ApiResponse<T = unknown> {
  code: number
  message: string
  traceId?: string
  data: T
}

/** 游标分页返回 */
export interface CursorPage<T> {
  list: T[]
  nextCursor: string
  hasMore: boolean
}

/** 用户资料 */
export interface UserProfile {
  userId: string
  nickname: string
  avatarUrl?: string
  signature?: string
  authLevel: number
  schoolId?: number
  schoolName?: string
  creditScore?: number
  memberStatus?: number
  benefits?: Record<string, unknown>
}

/** 他人名片（#9，脱敏；不含头像，头像字段按后端实际返回可选读取） */
export interface UserCard {
  nickname: string
  authLevel: number
  schoolName?: string
  distance?: string
  avatarUrl?: string
}

/** 信息流条目 */
export interface FeedItem {
  postId: string
  authorId: string
  authorName: string
  authorAvatar?: string
  content: string
  images: string[]
  likeCount: number
  commentCount: number
  collectCount: number
  liked: boolean
  collected: boolean
  auditStatus: number
  createdAt: string
}

/** 动态详情 */
export interface PostDetail {
  post: FeedItem
  comments: CommentItem[]
}

export interface CommentItem {
  commentId: string
  userId: string
  userName: string
  userAvatar?: string
  content: string
  parentId?: string
  auditStatus: number
  createdAt: string
}

/** 二手商品卡片 */
export interface GoodsItem {
  goodsId: string
  title: string
  category: string
  price: string
  cover: string
  description?: string
  sellerId: string
  sellerName?: string
  sellerAuthLevel?: number
  status: number
  createdAt: string
}

export interface GoodsDetail {
  goods: GoodsItem
  seller: {
    userId: string
    nickname: string
    authLevel: number
    schoolName?: string
  }
}

/** 与后端 OrderVO 一致：列表本身不含商品标题/封面，需按 goodsId 补查商品详情 */
export interface GoodsOrder {
  orderId: string
  orderNo: string
  goodsId: string
  buyerId: string
  sellerId: string
  amount: string
  status: number
  createTime: string
}

/** 会员套餐 */
export interface MemberPackage {
  packageId: number
  name: string
  price: string
  durationMonth: number
  benefits: string[]
}

/** 主页数据 */
export interface HomepageData {
  config: {
    coverKey?: string
    signature?: string
    modulesJson?: Record<string, boolean>
  }
  posts: FeedItem[]
  goods: GoodsItem[]
}
