// 游标分页列表组合式函数（口径：cursor+size → nextCursor+hasMore，不返总条数）
import { ref, type Ref } from 'vue'

export interface CursorFetcher<T> {
  (cursor?: string): Promise<{ list: T[]; nextCursor: string; hasMore: boolean }>
}

export function useCursorList<T>(fetcher: CursorFetcher<T>, size = 10) {
  const list: Ref<T[]> = ref([])
  const loading = ref(false)
  const finished = ref(false)
  const error = ref(false)
  let cursor: string | undefined
  /**
   * 请求批次号：reset() 递增。
   * 解决「切换筛选/分类时上一次请求还在途」的竞态——旧响应回来直接丢弃，
   * 既不串数据，也不会因为 `loading` 仍为 true 把新请求吃掉（表现为切 tab 后列表空白）。
   */
  let epoch = 0

  async function load(): Promise<void> {
    if (loading.value || finished.value) return
    const my = epoch
    loading.value = true
    error.value = false
    try {
      const page = await fetcher(cursor)
      if (my !== epoch) return
      list.value = list.value.concat(page.list)
      cursor = page.nextCursor
      finished.value = !page.hasMore || !page.nextCursor
    } catch {
      if (my !== epoch) return
      error.value = true
      finished.value = true
    } finally {
      // 只有当前批次才有权复位 loading，否则会误清新批次的加载态
      if (my === epoch) loading.value = false
    }
  }

  function reset(): void {
    epoch++
    list.value = []
    cursor = undefined
    finished.value = false
    error.value = false
    loading.value = false
  }

  return { list, loading, finished, error, size, load, reset }
}
