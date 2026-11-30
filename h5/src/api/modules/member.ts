// M4 会员/增值接口封装（#43–#47）
import { http, idemHeaders } from '@/api/request'
import type { MemberPackage } from '@/api/types'

/** #43 会员套餐列表 */
export function getMemberPackages(): Promise<{ list: MemberPackage[] }> {
  return http.get('/member-packages')
}

/** #44 创建会员订单 */
export function createMemberOrder(
  body: {
    packageId: number
    durationMonth: number
  },
  idempotencyKey?: string,
): Promise<{ orderNo: string; amount: string; status: number }> {
  return http.post('/member-orders', body, idemHeaders(idempotencyKey))
}

/** #45 增值服务订单（简版：1置顶 2曝光） */
export function createValueAddedOrder(
  body: {
    type: number
    targetId?: string
  },
  idempotencyKey?: string,
): Promise<{ orderNo: string; amount: string }> {
  return http.post('/value-added-orders', body, idemHeaders(idempotencyKey))
}

/** #47 订单状态查询/主动补单 */
export function getOrderStatus(no: string): Promise<{ status: number }> {
  return http.get(`/orders/${no}`)
}
