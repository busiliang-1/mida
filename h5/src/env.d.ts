/// <reference types="vite/client" />

interface ImportMetaEnv {
  readonly VITE_API_BASE: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}

// Capacitor 运行时注入的全局对象（仅安卓壳存在；H5 下为 undefined 走降级）
interface Window {
  Capacitor?: {
    isNativePlatform?: () => boolean
    Plugins?: Record<string, any>
  }
}
