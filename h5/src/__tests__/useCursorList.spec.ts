import { describe, it, expect } from 'vitest'
import { useCursorList } from '@/composables/useCursorList'

describe('useCursorList 游标分页', () => {
  it('跨页累积且不重不漏', async () => {
    let page = 0
    const pages = [
      { list: [{ id: '1' }], nextCursor: 'c1', hasMore: true },
      { list: [{ id: '2' }], nextCursor: '', hasMore: false },
    ]
    const { list, finished, load } = useCursorList<{ id: string }>(async () => pages[page++])
    await load()
    expect(list.value.map((x) => x.id)).toEqual(['1'])
    expect(finished.value).toBe(false)
    await load()
    expect(list.value.map((x) => x.id)).toEqual(['1', '2'])
    expect(finished.value).toBe(true)
  })

  it('reset 后重新从首页拉取', async () => {
    let cursor: string | undefined
    const seen: (string | undefined)[] = []
    const { load, reset } = useCursorList<{ id: string }>(async (c) => {
      cursor = c
      seen.push(c)
      return { list: [{ id: 'x' }], nextCursor: '', hasMore: false }
    })
    await load()
    reset()
    await load()
    expect(seen).toEqual([undefined, undefined])
  })

  it('切换筛选时旧请求在途：新请求照常发出，旧响应被丢弃（不空白、不串数据）', async () => {
    type Page = { list: { id: string }[]; nextCursor: string; hasMore: boolean }
    let resolveFirst!: (p: Page) => void
    const firstPage = new Promise<Page>((r) => (resolveFirst = r))
    let call = 0

    const { list, loading, load, reset } = useCursorList<{ id: string }>(async () => {
      call++
      if (call === 1) return firstPage
      return { list: [{ id: 'new' }], nextCursor: '', hasMore: false }
    })

    const stale = load() // 第一次请求，挂起不返回
    reset() // 用户切分类
    await load() // 新分类应立即拉取，不能被旧请求的 loading 吃掉
    expect(list.value.map((x) => x.id)).toEqual(['new'])

    // 旧请求此时才回来，必须被丢弃
    resolveFirst({ list: [{ id: 'old' }], nextCursor: 'c9', hasMore: true })
    await stale
    expect(list.value.map((x) => x.id)).toEqual(['new'])
    expect(loading.value).toBe(false)
  })
})
