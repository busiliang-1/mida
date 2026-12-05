import { describe, it, expect } from 'vitest'
import { resolveHomepageModules, normalizeHomepageData } from '@/utils/homepage'
import { normalizePackage } from '@/api/modules/member'
import { handleMockBridged } from '@/mock/bridge'

describe('前端甲检查报告：主页配置兼容', () => {
  it('支持后端默认 {modules, order} 结构', () => {
    expect(resolveHomepageModules({ modules: ['posts', 'goods'], order: ['posts', 'goods'] }))
      .toEqual({ posts: true, goods: true })
    expect(resolveHomepageModules({ modules: ['posts'] }))
      .toEqual({ posts: true, goods: false })
  })

  it('支持布尔对象，且显式 false 优先于数组', () => {
    expect(resolveHomepageModules({ posts: false, goods: true }))
      .toEqual({ posts: false, goods: true })
    expect(resolveHomepageModules({ posts: false, modules: ['posts', 'goods'] }))
      .toEqual({ posts: false, goods: true })
  })

  it('字段缺失时补空结构，不再读 undefined.signature', () => {
    const data = normalizeHomepageData(null)
    expect(data.config.signature).toBeUndefined()
    expect(data.posts).toEqual([])
    expect(data.goods).toEqual([])
  })
})

describe('前端甲检查报告：会员套餐后端口径', () => {
  it('packageId 为整数，months 映射为 durationMonth，权益 Map 转文案', () => {
    const p = normalizePackage({
      packageId: 2,
      name: '进阶会员',
      price: '25.90',
      months: 3,
      benefits: { feed_weight: '2', publish_daily_limit: '20' },
    })
    expect(p.packageId).toBe(2)
    expect(p.durationMonth).toBe(3)
    expect(p.benefits.some((b) => b.includes('每日发布次数'))).toBe(true)
  })

  it('Mock 套餐与后端枚举名称/价格一致，提交使用整数 packageId', () => {
    const list = handleMockBridged({ method: 'GET', url: '/member-packages' }).data.list
    expect(list[0]).toMatchObject({ packageId: 1, name: '基础会员', price: '9.9', durationMonth: 1 })
    expect(list[2]).toMatchObject({ packageId: 3, name: '年度会员', price: '88', durationMonth: 12 })

    const order = handleMockBridged({
      method: 'POST',
      url: '/member-orders',
      data: JSON.stringify({ packageId: 2, durationMonth: 3 }),
    })
    expect(order.code).toBe(0)
    expect(order.data.orderNo).toBeTruthy()
  })
})

describe('前端甲检查报告：二手订单字段对齐后端 OrderVO', () => {
  it('订单带 amount/goodsId，不再依赖 goodsTitle/cover', () => {
    const r = handleMockBridged({ method: 'GET', url: '/goods-orders', params: { role: 1, size: 10 } })
    expect(r.code).toBe(0)
    const first = r.data.list[0]
    expect(first).toHaveProperty('goodsId')
    expect(first).toHaveProperty('amount')
    expect(first).toHaveProperty('createTime')
    expect(first).not.toHaveProperty('goodsTitle')
  })
})
