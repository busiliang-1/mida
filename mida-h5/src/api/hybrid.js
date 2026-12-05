const V1_BASE = import.meta.env.VITE_V1_BASE || '/api/v1'
const CITY_DEFAULT = {
  cityCode: '513401',
  longitude: 102.2644,
  latitude: 27.8943,
  // 种子用户之间相距 8.6~9.7km，默认 3km 会一个人都看不到；后端默认值已同步为 10km
  radius: 10000
}

export const HYBRID_MODE =
  String(import.meta.env.VITE_API_MODE || '').toLowerCase() === 'hybrid'

function cleanPath(url) {
  return String(url || '').split('?')[0].replace(/\/+$/, '')
}

function pad(value) {
  return String(value).padStart(2, '0')
}

function toDateTime(value) {
  if (value === null || value === undefined || value === '') return value
  if (typeof value === 'string' && !/^\d+$/.test(value)) return value
  const date = new Date(Number(value))
  if (Number.isNaN(date.getTime())) return value
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`
}

function normalizeDemand(item) {
  if (!item || typeof item !== 'object') return item
  // 后端 MateDemandDO 的主键叫 demandId，Mock 里叫 id；统一成 demandId，
  // 否则列表页点进详情会拼出 /demand/undefined，后端 Long 转换直接 400。
  const demandId = item.demandId ?? item.id
  const publisherId = item.publisherId ?? item.userId
  return {
    ...item,
    demandId: demandId === undefined || demandId === null ? undefined : String(demandId),
    publisherId: publisherId === undefined || publisherId === null ? undefined : String(publisherId),
    startTime: toDateTime(item.startTime),
    endTime: toDateTime(item.endTime),
    createdAt: toDateTime(item.createTime || item.createdAt)
  }
}

function normalizeNearby(item) {
  if (!item || typeof item !== 'object') return item
  const distance =
    item.distance ??
    (item.distanceKm === undefined ? undefined : `${Number(item.distanceKm).toFixed(1)}km`)
  return {
    ...item,
    userId: String(item.userId),
    distance,
    schoolName: item.schoolName || (item.schoolId ? `学校 ${item.schoolId}` : '')
  }
}

function normalizeTransfer(item) {
  if (!item || typeof item !== 'object') return item
  return {
    ...item,
    transferId: item.transferId === undefined ? item.transferId : String(item.transferId),
    payerId: item.payerId === undefined ? item.payerId : String(item.payerId),
    payeeId: item.payeeId === undefined ? item.payeeId : String(item.payeeId),
    createdAt: toDateTime(item.createTime || item.createdAt),
    delayUntil: toDateTime(item.delayUntil)
  }
}

function normalizeSession(item) {
  if (!item || typeof item !== 'object') return item
  const type = Number(item.type)
  return {
    ...item,
    sessionId: String(item.sessionId),
    type,
    // 群聊优先用真实群名（成团自动建群取需求标题，群主还能改），没名字才回退默认文案
    title: type === 2 ? String(item.name || '').trim() || '搭子群聊' : '私聊',
    lastActiveTime: toDateTime(item.lastActiveTime),
    updatedAt: toDateTime(item.lastActiveTime || item.updatedAt),
    lastMessageAt: toDateTime(item.lastActiveTime || item.lastMessageAt)
  }
}

function normalizeMessage(item) {
  if (!item || typeof item !== 'object') return item
  return {
    ...item,
    messageId: String(item.messageId),
    sessionId: String(item.sessionId),
    senderId: String(item.senderId),
    createdAt: toDateTime(item.createdTime || item.createdAt),
    createdTime: toDateTime(item.createdTime)
  }
}

function normalizeGoodsStatus(status) {
  // 后端：0 在售 / 1 锁定 / 2 完成 / 3 下架
  // 页面：1 在售 / 2 已售出 / 3 已下架
  const value = Number(status)
  if (value === 0) return 1
  if (value === 1 || value === 2) return 2
  if (value === 3) return 3
  return value
}

function normalizeGoods(item) {
  if (!item || typeof item !== 'object') return item
  const images = Array.isArray(item.images) ? item.images : []
  return {
    ...item,
    itemId: String(item.goodsId),
    goodsId: String(item.goodsId),
    sellerId: String(item.sellerId),
    sellerName: item.sellerNickname || item.seller?.nickname || item.sellerName || '',
    imageUrl: images[0] || item.imageUrl || '',
    images,
    condition: item.condition || '二手',
    cityCode: item.cityCode || CITY_DEFAULT.cityCode,
    viewCount: Number(item.viewCount || 0),
    status: normalizeGoodsStatus(item.status),
    createdAt: toDateTime(item.createTime || item.createdAt)
  }
}

function normalizeGoodsOrder(item) {
  if (!item || typeof item !== 'object') return item
  // 后端二手是“下单锁货 → 线下确认完成”，没有支付/发货环节。
  // 这里映射成页面的展示状态，避免出现无法执行的支付、发货按钮。
  const status = Number(item.status)
  const uiStatus = status === 0 ? 2 : status === 1 ? 4 : 5
  return {
    ...item,
    orderId: String(item.orderId),
    itemId: String(item.goodsId),
    goodsId: String(item.goodsId),
    buyerId: String(item.buyerId),
    sellerId: String(item.sellerId),
    itemTitle: `闲置 #${item.goodsId}`,
    buyerName: '买家',
    sellerName: '卖家',
    status: uiStatus,
    offline: true,
    createdAt: toDateTime(item.createTime || item.createdAt)
  }
}

function useV1(config, url, originalPath, type, params) {
  config.url = url
  if (params !== undefined) config.params = params
  config.baseURL = V1_BASE
  config.__hybridV1 = true
  config.__hybridOriginalPath = originalPath
  config.__hybridV1Type = type || ''
  return true
}

const MEMBER_PLAN_MAP = {
  monthly: { packageId: 1, months: 1 },
  quarterly: { packageId: 2, months: 3 },
  annual: { packageId: 3, months: 12 },
  '1': { packageId: 1, months: 1 },
  '2': { packageId: 2, months: 3 },
  '3': { packageId: 3, months: 12 }
}

/**
 * hybrid 模式只做两件事：统一打到 /api/v1、按路径标注需要哪种响应归一化。
 * 不再把未适配的请求丢给 Mock——假成功会让页面显示假数据、接着拿假 ID 调真接口，
 * 最后变成"提示成功了但数据库没变""看主页 403"这类问题。后端没有的接口就让它真实报错。
 */
export function adaptHybridRequest(config) {
  if (!HYBRID_MODE) return false

  const method = String(config.method || 'get').toUpperCase()
  const path = cleanPath(config.url)
  const params = { ...(config.params || {}) }

  if (path.startsWith('/auth/')) {
    // 登录、验证码、注册、认证记录这一整组都在 /api/v1/auth/** 下，
    // /app-api/mate 里没有，走 mate 会直接 401「账号未登录」。
    return useV1(config, path, path, 'auth')
  } else if (path === '/users/profile' && (method === 'GET' || method === 'PUT')) {
    return useV1(config, path, path, 'profile')
  } else if (path === '/users/phone' && method === 'PUT') {
    // 换绑登录手机号：后端只有 /api/v1/users/phone，落到 mock 会假成功
    return useV1(config, path, path, 'profile')
  } else if (path === '/demands' && method === 'GET') {
    // 需求广场：v1 直接支持游标分页 + 城市/类型/排序筛选
    delete params.pageNo
    delete params.pageSize
    return useV1(config, path, path, 'demands', params)
  } else if (path === '/demands' && method === 'POST') {
    // 后端只回一个 demandId（Long），页面要的是 { demandId, status }
    return useV1(config, path, path, 'demand-create')
  } else if (path === '/demands/mine' && method === 'GET') {
    // 我发布的需求：审核中/已关闭也要能看到（必须放在 /demands/{id} 之前）
    return useV1(config, path, path, 'demand-mine')
  } else if (/^\/demands\/[^/]+$/.test(path) && method === 'GET') {
    return useV1(config, path, path, 'demand-detail')
  } else if (/^\/demands\/[^/]+\/signups$/.test(path) && method === 'GET') {
    // v1 直接回数组，页面要 { list, hasMore }
    return useV1(config, path, path, 'signup-list')
  } else if (/^\/demands\/[^/]+\/(signups|formation|participation|progress)(\/[^/]+)?$/.test(path)) {
    return useV1(config, path, path, 'plain')
  } else if (path === '/users/location' && method === 'POST') {
    return useV1(config, path, path, 'plain')
  } else if (path === '/files/upload' && method === 'POST') {
    // 图片上传：FormData 原样透传，不做 JSON 解析和响应归一化
    return useV1(config, path, path, 'plain')
  } else if (path === '/nearby/users' && method === 'GET') {
    // v1 的附近的人以“我上次上报的定位”为中心，只吃 cityCode/radius
    params.cityCode = params.cityCode || CITY_DEFAULT.cityCode
    params.radius = Number(params.radius || CITY_DEFAULT.radius)
    delete params.longitude
    delete params.latitude
    delete params.gender
    return useV1(config, path, path, 'nearby', params)
  } else if (path === '/matches/swipes' && method === 'POST') {
    return useV1(config, path, path, 'plain')
  } else if (path === '/reports' && method === 'POST') {
    return useV1(config, path, path, 'plain')
  } else if (/^\/notifications(?:\/[^/]+)*$/.test(path) && ['GET', 'PUT'].includes(method)) {
    // 站内系统通知：举报处置结果、内容下架这类平台动作回传到用户消息里
    return useV1(config, path, path, 'plain')
  } else {
    // 后端还有一组 /api/v1 的业务接口，路径和前端基本一致。
    if (path === '/wallet' && method === 'GET') {
      return useV1(config, path, path, 'wallet')
    }
    if (path === '/transfers' && (method === 'GET' || method === 'POST')) {
      return useV1(config, path, path, 'transfers')
    }
    if (/^\/transfers\/[^/]+$/.test(path) && method === 'GET') {
      return useV1(config, path, path, 'transfer-detail')
    }
    if (/^\/transfers\/[^/]+\/(receipt|cancellation)$/.test(path) && method === 'POST') {
      return useV1(config, path, path, 'transfer-action')
    }
    if (path === '/sessions' && method === 'GET') {
      return useV1(config, path, path, 'sessions')
    }
    if (/^\/sessions\/[^/]+$/.test(path) && method === 'GET') {
      return useV1(config, path, path, 'session-detail')
    }
    if (path === '/messages' && (method === 'GET' || method === 'POST')) {
      return useV1(config, path, path, 'messages')
    }
    if (/^\/messages\/[^/]+\/recall$/.test(path) && method === 'PATCH') {
      return useV1(config, path, path, 'message-action')
    }
    if (/^\/users\/[^/]+\/homepage$/.test(path) && method === 'GET') {
      return useV1(config, path, path, 'plain')
    }
    if (/^\/cards\/[^/]+\/[^/]+$/.test(path) && method === 'GET') {
      return useV1(config, path, path, 'card')
    }
    if (path === '/blacklists' && method === 'POST') {
      return useV1(config, path, path, 'blacklist')
    }
    if (/^\/blacklists\/[^/]+$/.test(path) && method === 'DELETE') {
      return useV1(config, path, path, 'blacklist')
    }

    // 以下接口后端已经实现，路径和前端一致；前端暂时没有页面，先做通 API 层。
    if (path === '/feeds' && method === 'GET') {
      return useV1(config, path, path, 'plain')
    }
    if (/^\/posts(?:[\/].*)?$/.test(path) && ['GET', 'POST', 'PUT', 'DELETE'].includes(method)) {
      return useV1(config, path, path, 'plain')
    }
    if (/^\/users\/[^/]+\/follows$/.test(path) && (method === 'POST' || method === 'DELETE')) {
      return useV1(config, path, path, 'plain')
    }
    if (path === '/homepages/config' && method === 'PUT') {
      return useV1(config, path, path, 'plain')
    }
    if (/^\/splits\/[^/]+(?:[\/].*)?$/.test(path)) {
      return useV1(config, path, path, 'plain')
    }
    if (/^\/orders\/[^/]+$/.test(path) && method === 'GET') {
      return useV1(config, path, path, 'plain')
    }
    if (path === '/value-added-orders' && method === 'POST') {
      return useV1(config, path, path, 'plain')
    }
    if (/^\/goods-orders\/[^/]+\/confirm$/.test(path) && method === 'PATCH') {
      return useV1(config, path, path, 'goods-order-confirm')
    }

    // 会员：后端 /membership 已经把「我的状态 + 套餐」聚合好了，路径一致直接透传
    if (path === '/membership' && method === 'GET') {
      return useV1(config, path, path, 'plain')
    }
    if (path === '/membership/orders' && method === 'POST') {
      // 后端 /membership/orders 直接吃 { planId, payPassword }，不用再换算 packageId
      return useV1(config, path, path, 'plain')
    }
    if (path === '/membership/orders' && method === 'GET') {
      return useV1(config, path, path, 'plain')
    }

    // 二手：后端是 /goods，且状态码与页面不同。
    if (path === '/secondhand/items' && method === 'GET') {
      if (params.mine) return false // 后端没有“只看我发布的”筛选
      const nextParams = { size: Number(params.size || 10) }
      if (params.category) nextParams.category = params.category
      if (params.cursor) nextParams.cursor = params.cursor
      return useV1(config, '/goods', path, 'goods-list', nextParams)
    }
    if (/^\/secondhand\/items\/[^/]+$/.test(path) && method === 'GET') {
      return useV1(config, `/goods/${path.split('/')[3]}`, path, 'goods-detail')
    }
    if (path === '/secondhand/items' && method === 'POST') {
      const payload = typeof config.data === 'string' ? JSON.parse(config.data) : { ...(config.data || {}) }
      const images = payload.imageUrl ? [payload.imageUrl] : []
      config.data = {
        title: payload.title,
        category: payload.category,
        price: Number(payload.price),
        description: payload.description || '',
        images
      }
      return useV1(config, '/goods', path, 'goods-publish')
    }
    if (/^\/secondhand\/items\/[^/]+$/.test(path) && method === 'PATCH') {
      const payload = typeof config.data === 'string' ? JSON.parse(config.data) : { ...(config.data || {}) }
      if (Number(payload.status) === 3) {
        return useV1(config, `/goods/${path.split('/')[3]}/off`, path, 'goods-off')
      }
      return false // 后端没有重新上架接口
    }
    if (path === '/secondhand/orders' && method === 'POST') {
      const payload = typeof config.data === 'string' ? JSON.parse(config.data) : { ...(config.data || {}) }
      config.data = undefined
      return useV1(config, `/goods/${payload.itemId}/orders`, path, 'goods-order-create')
    }
    if (path === '/secondhand/orders' && method === 'GET') {
      const role = params.role === 'seller' ? 2 : 1
      const nextParams = { role, size: Number(params.size || 10) }
      if (params.cursor) nextParams.cursor = params.cursor
      return useV1(config, '/goods-orders', path, 'goods-orders', nextParams)
    }

    // ---- 以下为当前页面实际在用的路径，后端 /api/v1 下都有同名接口，直接透传 ----
    if (/^\/goods(?:\/.*)?$/.test(path)) {
      return useV1(config, path, path, 'plain')
    }
    if (/^\/goods-orders(?:\/.*)?$/.test(path)) {
      return useV1(config, path, path, 'plain')
    }
    if (/^\/payments(?:\/.*)?$/.test(path)) {
      return useV1(config, path, path, 'plain')
    }
    if (path === '/matches' || /^\/matches\/.+$/.test(path)) {
      return useV1(config, path, path, 'plain')
    }
    if (/^\/sessions\/groups$/.test(path)) {
      return useV1(config, path, path, 'plain')
    }
    if (path === '/member-packages' || path === '/member-orders' || path === '/value-added-orders') {
      return useV1(config, path, path, 'plain')
    }
    if (path === '/users/search') {
      // 按昵称模糊 / 用户 ID 精确找人
      return useV1(config, path, path, 'plain')
    }
    if (path === '/users/credit') {
      return useV1(config, path, path, 'plain')
    }
    if (path === '/splits' || /^\/splits\/[^/]+/.test(path)) {
      return useV1(config, path, path, 'plain')
    }
    if (/^\/orders\/[^/]+$/.test(path)) {
      return useV1(config, path, path, 'plain')
    }

    // 兜底：仍然是真实接口，只是没有专门的响应归一化。
    // 宁可在页面上看到真实的 404/500，也不要 Mock 出来的假成功。
    if (import.meta.env.DEV) {
      console.warn('[hybrid] 未显式适配的接口，已直连 /api/v1：', method, path)
    }
    return useV1(config, path, path, 'plain')
  }
}

/**
 * 把后端返回的数据改成页面现在使用的结构。
 * 只处理后端真实响应，Mock 响应原样不动。
 */
export function adaptHybridResponse(response) {
  if (response?.config?.__hybridReal) {
    return adaptMateResponse(response)
  }
  if (response?.config?.__hybridV1) {
    return adaptV1Response(response)
  }
  return response
}

function adaptMateResponse(response) {
  const body = response.data
  if (!body || typeof body !== 'object' || !('data' in body)) return response

  const method = String(response.config.method || 'get').toUpperCase()
  const path = response.config.__hybridOriginalPath || ''
  const data = body.data

  if (path === '/demands' && method === 'GET') {
    const list = Array.isArray(data?.list) ? data.list.map(normalizeDemand) : []
    const pageNo = Number(response.config.__hybridPageNo || 1)
    const pageSize = Number(response.config.params?.pageSize || 10)
    const total = Number(data?.total || 0)
    const hasMore = pageNo * pageSize < total
    body.data = {
      list,
      total,
      nextCursor: hasMore ? String(pageNo + 1) : '',
      hasMore
    }
  } else if (/^\/demands\/[^/]+$/.test(path) && method === 'GET') {
    body.data = { demand: normalizeDemand(data), signupStatus: null }
  } else if (path === '/demands' && method === 'POST') {
    body.data = { demandId: String(data), status: 1 }
  } else if (/^\/demands\/[^/]+\/signups$/.test(path) && method === 'GET') {
    const list = Array.isArray(data) ? data : []
    body.data = { list, total: list.length, nextCursor: '', hasMore: false }
  } else if (path === '/nearby/users' && method === 'GET') {
    const list = (Array.isArray(data) ? data : data?.list || []).map(normalizeNearby)
    body.data = { list, total: list.length, nextCursor: '', hasMore: false }
  } else if (path === '/auth/sms-codes' && method === 'POST') {
    body.data = { sent: true }
  } else if (path === '/auth/verifications' && method === 'POST') {
    body.data = { recordId: String(data), verifyResult: 1, authLevel: 0 }
  } else if (path === '/users/profile' && method === 'GET') {
    body.data = { ...(data || {}), benefits: data?.benefits || {} }
  }

  return response
}

function adaptV1Response(response) {
  const body = response.data
  if (!body || typeof body !== 'object' || !('data' in body)) return response

  const type = response.config.__hybridV1Type
  const data = body.data

  if (type === 'auth') {
    const path = response.config.__hybridOriginalPath || ''
    const method = String(response.config.method || '').toUpperCase()
    if (path === '/auth/sms-codes' && method === 'POST') {
      // 后端返回 Boolean，页面既认 true 也认 { sent: true }
      body.data = data === true ? { sent: true } : data
    } else if (path === '/auth/verifications' && method === 'POST') {
      // 后端只回自增记录号，页面按 recordId 展示
      body.data = { recordId: String(data), verifyResult: 1, authLevel: 0 }
    }
  } else if (type === 'profile' && data) {
    body.data = { ...data, benefits: data.benefits || {} }
  } else if (type === 'demands' && data) {
    const list = Array.isArray(data.list) ? data.list.map(normalizeDemand) : []
    body.data = {
      ...data,
      list,
      total: Number(data.total ?? list.length),
      nextCursor: data.nextCursor ?? '',
      hasMore: Boolean(data.hasMore)
    }
  } else if (type === 'demand-create') {
    // 发布需求失败时 data 为 null，别硬塞一个 "null" 当 ID
    body.data = data === null || data === undefined
      ? { demandId: '', status: 1 }
      : { demandId: String(data?.demandId ?? data), status: Number(data?.status ?? 1) }
  } else if (type === 'demand-mine') {
    const list = (Array.isArray(data?.list) ? data.list : []).map(normalizeDemand)
    body.data = {
      list,
      total: Number(data?.total ?? list.length),
      nextCursor: data?.nextCursor ?? '',
      hasMore: Boolean(data?.hasMore)
    }
  } else if (type === 'signup-list') {
    const list = (Array.isArray(data) ? data : data?.list || []).map((item) => ({
      ...item,
      signupId: String(item.signupId ?? item.id ?? ''),
      userId: String(item.userId ?? ''),
      creditScore: item.creditScore ?? item.creditSnapshot ?? null
    }))
    body.data = { list, total: list.length, nextCursor: '', hasMore: false }
  } else if (type === 'demand-detail' && data) {
    body.data = { demand: normalizeDemand(data), signupStatus: data.signupStatus ?? null }
  } else if (type === 'nearby') {
    const list = (Array.isArray(data) ? data : data?.list || []).map(normalizeNearby)
    body.data = {
      list,
      total: Number(data?.total ?? list.length),
      nextCursor: data?.nextCursor ?? '',
      hasMore: Boolean(data?.hasMore)
    }
  } else if (type === 'wallet' && data) {
    body.data = {
      ...data,
      available: Number(data.available || 0),
      frozen: Number(data.frozen || 0),
      remainQuota: Number(data.remainQuota || 0)
    }
  } else if (type === 'transfers' && data?.list) {
    body.data = { ...data, list: data.list.map(normalizeTransfer) }
  } else if (type === 'transfer-detail' && data?.transfer) {
    body.data = { ...data, transfer: normalizeTransfer(data.transfer) }
  } else if (type === 'sessions' && data?.list) {
    body.data = { ...data, list: data.list.map(normalizeSession) }
  } else if (type === 'session-detail' && data?.session) {
    body.data = { ...data, session: normalizeSession(data.session) }
  } else if (type === 'messages' && data?.list) {
    body.data = { ...data, list: data.list.map(normalizeMessage) }
  } else if (type === 'goods-list' && data?.list) {
    body.data = { ...data, list: data.list.map(normalizeGoods) }
  } else if (type === 'goods-detail' && data?.goods) {
    body.data = {
      item: normalizeGoods(data.goods),
      seller: data.seller
        ? {
            ...data.seller,
            userId: String(data.seller.userId),
            creditScore: 600,
            schoolName: data.seller.schoolName || ''
          }
        : null
    }
  } else if (type === 'goods-publish' && data) {
    body.data = { itemId: String(data.goodsId), goodsId: String(data.goodsId), status: normalizeGoodsStatus(data.status) }
  } else if (type === 'goods-off' && data) {
    body.data = { status: normalizeGoodsStatus(data) }
  } else if (type === 'goods-order-create' && data) {
    body.data = {
      order: {
        orderNo: data.orderNo,
        status: 2,
        rawStatus: data.status,
        offline: true
      },
      orderNo: data.orderNo
    }
  } else if (type === 'goods-orders' && data?.list) {
    body.data = { ...data, list: data.list.map(normalizeGoodsOrder) }
  } else if (type === 'goods-order-confirm') {
    body.data = {
      status: Number(data) === 1 ? 4 : 2,
      rawStatus: data,
      offline: true
    }
  } else if (type === 'membership-packages') {
    const packages = Array.isArray(data) ? data : []
    body.data = {
      status: 0,
      planId: '',
      planName: '',
      expireAt: '',
      totalSaved: '0.00',
      packages
    }
  }

  return response
}
