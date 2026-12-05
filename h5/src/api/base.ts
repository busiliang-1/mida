// 运行时接口地址（A3 壳内可改 IP，不必重新打包）
// 优先级：localStorage 覆盖 > .env 的 VITE_API_BASE > 相对 /api/v1（走 vite 代理）
const STORAGE_KEY = 'mida_api_base'
const FALLBACK = import.meta.env.VITE_API_BASE || '/api/v1'

export function getApiBase(): string {
  try {
    const saved = localStorage.getItem(STORAGE_KEY)
    if (saved) return saved
  } catch {
    // 隐私模式/无 localStorage 时忽略，直接用默认值
  }
  return FALLBACK
}

/** 传空字符串即恢复默认（.env 配置） */
export function setApiBase(value: string): void {
  const v = value.trim().replace(/\/+$/, '')
  try {
    if (v) localStorage.setItem(STORAGE_KEY, v)
    else localStorage.removeItem(STORAGE_KEY)
  } catch {
    // 忽略存储异常
  }
}

/** 打包进包的默认地址，供自检页展示「默认值」 */
export function getDefaultApiBase(): string {
  return FALLBACK
}

/** 由 API base 反推服务主机：'/api/v1' → ''；'http://ip:48080/api/v1' → 'http://ip:48080' */
export function getApiOrigin(): string {
  return getApiBase().replace(/\/api\/v1\/?$/, '')
}
