import { beforeAll, describe, expect, it, vi } from 'vitest'

let adaptHybridRequest
let social

beforeAll(async () => {
  vi.stubEnv('VITE_API_MODE', 'hybrid')
  vi.resetModules()
  ;({ adaptHybridRequest } = await import('@/api/hybrid'))
  social = await import('@/constants/social')
})

function config(url, method, data) {
  return { url, method, data, params: {}, headers: {} }
}

describe('动态与主页数据口径', () => {
  it('只给三种信息流类型，默认推荐', () => {
    expect(social.FEED_TYPES.map((item) => item.value)).toEqual(['recommend', 'follow', 'school'])
    expect(social.FEED_TYPES[0].label).toBe('推荐')
  })

  it('动态时间能给相对时间和空值兜底', () => {
    expect(social.formatPostTime('')).toBe('')
    expect(social.formatPostTime('not-a-date')).toBe('')
    expect(social.formatPostTime(new Date(Date.now() - 30 * 1000))).toBe('刚刚')
    expect(social.formatPostTime(new Date(Date.now() - 3 * 60 * 60 * 1000))).toBe('3 小时前')
  })

  it('审核状态和分摊状态都有中文', () => {
    expect(social.postAuditText(0)).toBe('审核中')
    expect(social.postAuditText(1)).toBe('已通过')
    expect(social.splitStatusText(0)).toBe('待填总额')
    expect(social.splitStatusText(3)).toBe('已完成')
    expect(social.splitStatusText(99)).toBe('未知状态')
  })

  it('主页模块顺序可以存和读', () => {
    expect(social.orderModules('goods-first')).toEqual(['goods', 'posts'])
    expect(social.homepageOrderOf({ modulesJson: { modules: ['goods', 'posts'] } })).toBe('goods-first')
    expect(social.homepageOrderOf({})).toBe('posts-first')
  })

  it('封面 key 不认识时退回落日橙', () => {
    expect(social.coverThemeOf('theme:mint').name).toBe('薄荷绿')
    expect(social.coverThemeOf('homepage/cover/uuid').name).toBe('落日橙')
  })

  it('评论按 parentId 归到一级评论下面', () => {
    const rows = [
      { commentId: '1', parentId: null, content: '一级' },
      { commentId: '2', parentId: '1', content: '回复一' },
      { commentId: '3', parentId: '1', content: '回复二' },
      { commentId: '4', parentId: null, content: '另一条一级' }
    ]
    const threads = social.buildCommentThreads(rows)
    expect(threads.map((item) => item.commentId)).toEqual(['1', '4'])
    expect(threads[0].replies.map((item) => item.commentId)).toEqual(['2', '3'])
  })

  it('父评论不在当前列表时按一级展示，不丢评论', () => {
    const threads = social.buildCommentThreads([
      { commentId: '2', parentId: '999', content: '父评论翻页了' }
    ])
    expect(threads).toHaveLength(1)
    expect(threads[0].commentId).toBe('2')
  })

  it('空评论列表返回空数组', () => {
    expect(social.buildCommentThreads()).toEqual([])
    expect(social.buildCommentThreads([])).toEqual([])
  })
})

describe('新页面后端路径映射', () => {
  it('个人主页、关注、分摊确认、增值下单都走 v1', () => {
    for (const [url, method] of [
      ['/users/2001/homepage', 'get'],
      ['/users/2001/follows', 'delete'],
      ['/splits/9/total', 'post'],
      ['/splits/9/confirmations', 'post'],
      ['/homepages/config', 'put'],
      ['/value-added-orders', 'post'],
      ['/orders/MF123', 'get']
    ]) {
      const cfg = config(url, method, {})
      expect(adaptHybridRequest(cfg), `${method} ${url}`).toBe(true)
      expect(cfg.baseURL).toBe('/api/v1')
    }
  })
})
