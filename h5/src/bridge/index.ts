// A3 安卓壳桥接层（src/bridge）
// 约定（contract/bridge.md 口径）：
//   Bridge.call('xxx', opts) → Promise<{code, data?}>
//   - 统一 Promise + 超时（默认 10s）+ 只 resolve 一次
//   - 回调只触发一次，超时按失败（code 5001）
//   - 原生不可用（H5/浏览器）自动降级，关壳后 H5 全流程仍可用
import { wgs84ToGcj02 } from '@/utils/geo'
import { getApiOrigin } from '@/api/base'

export interface BridgeResult<T = unknown> {
  code: number
  message?: string
  data?: T
}

export interface BridgeOptions {
  timeout?: number
  throttle?: number
}

const DEFAULT_TIMEOUT = 10000

function isNative(): boolean {
  return typeof window !== 'undefined' && !!window.Capacitor?.isNativePlatform?.()
}

function getPlugin<T = any>(name: string): T | undefined {
  if (typeof window === 'undefined') return undefined
  return window.Capacitor?.Plugins?.[name] as T | undefined
}

/**
 * 通用桥接调用：确保 Promise 只 resolve 一次、超时按失败。
 * native 处理器与 web 降级处理器二选一，先到先得。
 */
export function call<T = unknown>(
  name: string,
  opts: BridgeOptions = {},
  runNative?: () => Promise<BridgeResult<T>>,
  runWeb?: () => Promise<BridgeResult<T>>,
): Promise<BridgeResult<T>> {
  return new Promise<BridgeResult<T>>((resolve) => {
    let settled = false
    const done = (res: BridgeResult<T>) => {
      if (settled) return
      settled = true
      clearTimeout(timer)
      resolve(res)
    }
    const timer = setTimeout(
      () => done({ code: 5001, message: `${name} 超时` }),
      opts.timeout ?? DEFAULT_TIMEOUT,
    )

    const task = isNative() && runNative ? runNative() : runWeb ? runWeb() : null
    if (!task) {
      done({ code: 5001, message: `${name} 无可用实现` })
      return
    }
    task.then(done).catch((e: Error) => done({ code: 5001, message: e?.message || '桥接失败' }))
  })
}

/** 定位：原生 @capacitor/geolocation，降级浏览器 navigator.geolocation；坐标统一转 GCJ-02 */
export async function getLocation(
  opts: BridgeOptions = {},
): Promise<BridgeResult<{ lng: number; lat: number; coordType: string }>> {
  const native = async (): Promise<BridgeResult<{ lng: number; lat: number; coordType: string }>> => {
    const geo = getPlugin<{ getCurrentPosition: (o: object) => Promise<{ coords: { longitude: number; latitude: number } }> }>('Geolocation')
    if (!geo) return { code: 5001, message: '定位插件未注册' }
    const res = await geo.getCurrentPosition({ enableHighAccuracy: true, timeout: opts.timeout ?? DEFAULT_TIMEOUT })
    const { lng, lat } = wgs84ToGcj02(res.coords.longitude, res.coords.latitude)
    return { code: 0, data: { lng, lat, coordType: 'GCJ02' } }
  }
  const web = () =>
    new Promise<BridgeResult<{ lng: number; lat: number; coordType: string }>>((resolve) => {
      if (!navigator.geolocation) {
        resolve({ code: 5001, message: '浏览器不支持定位' })
        return
      }
      navigator.geolocation.getCurrentPosition(
        (pos) => {
          const { lng, lat } = wgs84ToGcj02(pos.coords.longitude, pos.coords.latitude)
          resolve({ code: 0, data: { lng, lat, coordType: 'GCJ02' } })
        },
        (e) => resolve({ code: 5001, message: e?.message || '定位失败' }),
        { enableHighAccuracy: true, timeout: opts.timeout ?? DEFAULT_TIMEOUT },
      )
    })
  return call('location.get', opts, native, web)
}

/** 相机：原生 @capacitor/camera，降级 <input type=file>（返回 object_key 占位，实际先传文件服务） */
export async function captureImage(
  opts: BridgeOptions = {},
): Promise<BridgeResult<{ dataUrl?: string }>> {
  const native = async (): Promise<BridgeResult<{ dataUrl?: string }>> => {
    const camera = getPlugin<{ getPhoto: (o: object) => Promise<{ dataUrl?: string; webPath?: string }> }>('Camera')
    if (!camera) return { code: 5001, message: '相机插件未注册' }
    const photo = await camera.getPhoto({ quality: 80, resultType: 'dataUrl' })
    return { code: 0, data: { dataUrl: photo.dataUrl ?? photo.webPath } }
  }
  const web = () =>
    new Promise<BridgeResult<{ dataUrl?: string }>>((resolve) => {
      const input = document.createElement('input')
      input.type = 'file'
      input.accept = 'image/*'
      input.onchange = () => {
        const file = input.files?.[0]
        if (!file) return resolve({ code: 5001, message: '未选择图片' })
        const reader = new FileReader()
        reader.onload = () => resolve({ code: 0, data: { dataUrl: String(reader.result) } })
        reader.readAsDataURL(file)
      }
      input.click()
    })
  return call('camera.capture', opts, native, web)
}

/** 推送：原生 @capacitor/push-notifications，一期仅在线/本地通知 */
export async function requestPush(
  opts: BridgeOptions = {},
): Promise<BridgeResult<{ granted: boolean }>> {
  const native = async (): Promise<BridgeResult<{ granted: boolean }>> => {
    const push = getPlugin<{ requestPermissions: () => Promise<{ receive: string }> }>('PushNotifications')
    if (!push) return { code: 5001, message: '推送插件未注册' }
    const perm = await push.requestPermissions()
    return { code: 0, data: { granted: perm.receive === 'granted' } }
  }
  const web = async (): Promise<BridgeResult<{ granted: boolean }>> => {
    if (!('Notification' in window)) return { code: 0, data: { granted: false } }
    const perm = await Notification.requestPermission()
    return { code: 0, data: { granted: perm === 'granted' } }
  }
  return call('push.request', opts, native, web)
}

/** 支付：跳 Mock 收银台（替身，账务逻辑后端全真） */
export function openCashier(
  orderNo: string,
  opts: BridgeOptions = {},
): Promise<BridgeResult<{ opened: boolean }>> {
  const web = async (): Promise<BridgeResult<{ opened: boolean }>> => {
    // 与请求层共用运行时地址：壳内改过 IP 时收银台也跟着走
    window.open(`${getApiOrigin()}/mock/pay/${orderNo}`, '_blank')
    return { code: 0, data: { opened: true } }
  }
  return call('pay.open', opts, undefined, web)
}

export const Bridge = {
  call,
  getLocation,
  captureImage,
  requestPush,
  openCashier,
}
