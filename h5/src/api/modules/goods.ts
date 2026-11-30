// M7 二手交易接口封装（#65–#71）
import { http, idemHeaders } from '@/api/request'
import type { CursorPage, GoodsItem, GoodsDetail, GoodsOrder } from '@/api/types'

/** #65 挂售二手（需 L3；未 L3 → 1003） */
export function publishGoods(
  body: {
    title: string
    category: string
    price: string
    description?: string
    images: string[]
  },
  idempotencyKey?: string,
): Promise<{ goodsId: string; status: number }> {
  return http.post('/goods', body, idemHeaders(idempotencyKey))
}

/** #66 二手列表（分类筛选，游标分页） */
export function getGoodsList(params: {
  category?: string
  cursor?: string
  size?: number
}): Promise<CursorPage<GoodsItem>> {
  return http.get('/goods', params)
}

/** #67 二手详情 */
export function getGoodsDetail(id: string): Promise<GoodsDetail> {
  return http.get(`/goods/${id}`)
}

/** #68 下架（仅卖家，需 L3） */
export function offGoods(id: string): Promise<{ status: number }> {
  return http.patch(`/goods/${id}/off`)
}

/** #69 二手下单（需 L2，不能买自己） */
export function createGoodsOrder(
  id: string,
  idempotencyKey?: string,
): Promise<{ orderNo: string; status: number }> {
  return http.post(`/goods/${id}/orders`, undefined, idemHeaders(idempotencyKey))
}

/** #70 线下确认完成（发 goods.sold，无资金托管） */
export function confirmGoodsOrder(
  id: string,
  idempotencyKey?: string,
): Promise<{ status: number }> {
  return http.patch(`/goods-orders/${id}/confirm`, undefined, idemHeaders(idempotencyKey))
}

/** #71 我的二手订单（role: 1买 2卖） */
export function getGoodsOrders(params: {
  role?: number
  cursor?: string
}): Promise<CursorPage<GoodsOrder>> {
  return http.get('/goods-orders', params)
}
