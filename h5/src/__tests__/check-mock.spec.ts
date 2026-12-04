import { describe, it, expect } from 'vitest'
import { handleMockBridged } from '@/mock/bridge'

describe('Mock 适配层（前端甲数据 → 前端乙组件结构）', () => {
  it('信息流：FeedItem 字段齐全', () => {
    const r = handleMockBridged({ method: 'GET', url: '/feeds', params: { type: 'recommend', size: 10 } })
    expect(r.code).toBe(0)
    expect(r.data.list.length).toBeGreaterThan(0)
    const first = r.data.list[0]
    expect(first).toHaveProperty('postId')
    expect(first).toHaveProperty('authorName')
    expect(first).toHaveProperty('createdAt')
  })

  it('商品列表：GoodsItem 字段齐全且状态已映射', () => {
    const r = handleMockBridged({ method: 'GET', url: '/goods', params: { size: 10 } })
    expect(r.code).toBe(0)
    const first = r.data.list[0]
    expect(first).toHaveProperty('goodsId')
    expect(first).toHaveProperty('cover')
    expect([0, 1, 2, 3]).toContain(first.status)
  })

  it('会员套餐：从常量注入 MemberPackage', () => {
    const r = handleMockBridged({ method: 'GET', url: '/member-packages' })
    expect(r.code).toBe(0)
    expect(r.data.list.length).toBe(3)
    expect(r.data.list[0]).toHaveProperty('packageId')
    expect(r.data.list[0]).toHaveProperty('durationMonth')
  })

  it('动态详情：合成 {post, comments} 结构', () => {
    const r = handleMockBridged({ method: 'GET', url: '/posts/P1001' })
    expect(r.code).toBe(0)
    expect(r.data.post).toHaveProperty('postId')
    expect(r.data.post).toHaveProperty('authorName')
    expect(Array.isArray(r.data.comments)).toBe(true)
  })

  it('个人主页：posts/goods 均已适配', () => {
    const r = handleMockBridged({ method: 'GET', url: '/users/2411030055/homepage' })
    expect(r.code).toBe(0)
    expect(r.data.posts[0]).toHaveProperty('postId')
    expect(r.data.goods[0]).toHaveProperty('goodsId')
  })
})
