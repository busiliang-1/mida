// M4 会员/增值接口封装（#43–#47）
import { http, idemHeaders } from '@/api/request'
import type { MemberPackage } from '@/api/types'
import { toBenefitTexts } from '@/utils/memberPackage'

type RawPackage = Omit<Partial<MemberPackage>, 'benefits'> & { months?: number; benefits?: unknown }

/** 后端返回数组且字段为 months/Map；Mock 走 {list}。两种响应都归一到页面结构。 */
export function normalizePackage(raw: RawPackage): MemberPackage {
  return {
    packageId: Number(raw.packageId ?? 1),
    name: String(raw.name ?? ''),
    price: String(raw.price ?? '0'),
    durationMonth: Number(raw.durationMonth ?? raw.months ?? 1),
    benefits: toBenefitTexts(raw.benefits),
  }
}

/** #43 会员套餐列表 */
export async function getMemberPackages(): Promise<MemberPackage[]> {
  const res = await http.get<MemberPackage[] | { list?: RawPackage[] } | null>('/member-packages')
  const rows = Array.isArray(res) ? res : (res?.list ?? [])
  return rows.map((item) => normalizePackage(item as RawPackage))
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
