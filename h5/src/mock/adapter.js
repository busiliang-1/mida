import { handleMockBridged } from './bridge'
import { resetState } from './state'

export function mockAdapter(config) {
  const delay = 120 + Math.floor(Math.random() * 180)
  return new Promise((resolve) => {
    setTimeout(() => {
      let envelope
      try {
        envelope = handleMockBridged(config)
      } catch (e) {
        envelope = { code: 1001, data: null, msg: `Mock 处理失败：${e.message}` }
      }
      resolve({
        data: envelope,
        status: 200,
        statusText: 'OK',
        headers: {},
        config,
        request: {}
      })
    }, delay)
  })
}

if (typeof window !== 'undefined') {
  window.__resetMidaMock = () => {
    resetState()
    window.location.reload()
  }
}
