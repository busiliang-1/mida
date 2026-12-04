// 主页数据兼容层：后端 #56 的 modulesJson 默认是 {modules:['posts','goods'], order:[...]}，
// 而编辑侧可以提交 {posts:false, goods:true} 这类布尔对象，两种结构都要能正确控制模块显隐。
import type { HomepageData } from '@/api/types'

type ModulesJson = Record<string, unknown> | null | undefined

/** 缺省视为全部开启；布尔值优先，其次按 modules 数组白名单判断 */
export function resolveHomepageModules(modulesJson: ModulesJson): { posts: boolean; goods: boolean } {
  const obj = modulesJson && typeof modulesJson === 'object' ? modulesJson : {}
  const inList = (key: string): boolean => {
    if (Array.isArray(obj.modules)) return obj.modules.map(String).includes(key)
    return true
  }
  return {
    posts: typeof obj.posts === 'boolean' ? obj.posts : inList('posts'),
    goods: typeof obj.goods === 'boolean' ? obj.goods : inList('goods'),
  }
}

/** getHomepage 返回 null / 字段缺失时，补出可直接渲染的空结构 */
export function normalizeHomepageData(raw: unknown): HomepageData {
  const source = raw && typeof raw === 'object' ? (raw as Record<string, any>) : {}
  const config = source.config && typeof source.config === 'object' ? source.config : {}
  return {
    ...source,
    config: { ...config },
    posts: Array.isArray(source.posts) ? source.posts : [],
    goods: Array.isArray(source.goods) ? source.goods : [],
  }
}
