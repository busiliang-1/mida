import { Client } from '@stomp/stompjs'
import SockJS from 'sockjs-client'

const WS_BASE = import.meta.env.VITE_WS_BASE || ''

/**
 * 后端 ImWebSocketConfiguration 注册的是原生 STOMP 端点（registry.addEndpoint("/ws")，
 * 没有 withSockJS()）。所以浏览器必须用原生 WebSocket 直连 /ws，
 * 一旦走 SockJS 就会先 GET /ws/info，后端没有这个路由直接 404，
 * 表现为"实时连接不可用，已切换为轮询"。
 *
 * 这里默认原生，只有显式配置 VITE_WS_TRANSPORT=sockjs 时才回退 SockJS
 * （留给以后真给端点加 .withSockJS() 的场景）。
 */
const TRANSPORT = String(import.meta.env.VITE_WS_TRANSPORT || 'native').toLowerCase()
const USE_SOCKJS = TRANSPORT === 'sockjs'

function resolveNativeWsUrl(token) {
  const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
  const base = WS_BASE
    ? WS_BASE.replace(/^http/, 'ws').replace(/\/$/, '')
    : `${protocol}//${window.location.host}`
  return `${base}/ws?token=${encodeURIComponent(token || '')}`
}

function resolveSockJsUrl() {
  if (WS_BASE) return `${WS_BASE.replace(/\/$/, '')}/ws`
  return `${window.location.origin}/ws`
}

export function createChatSocket({ token, onMessage, onCardUpdate, onStateChange }) {
  const options = {
    connectHeaders: { Authorization: `Bearer ${token}` },
    reconnectDelay: 5000,
    heartbeatIncoming: 10000,
    heartbeatOutgoing: 10000,
    debug: () => {}
  }
  if (USE_SOCKJS) {
    options.webSocketFactory = () => new SockJS(resolveSockJsUrl())
  } else {
    // 原生 WebSocket 无法自定义请求头，token 放 query，后端 ImHandshakeInterceptor 读取
    options.brokerURL = resolveNativeWsUrl(token)
  }

  const client = new Client(options)

  client.onConnect = () => {
    onStateChange?.('online')
    client.subscribe('/user/queue/messages', (frame) => {
      try {
        onMessage?.(JSON.parse(frame.body))
      } catch (e) {
        onStateChange?.('error')
      }
    })
    client.subscribe('/user/queue/card-update', (frame) => {
      try {
        onCardUpdate?.(JSON.parse(frame.body))
      } catch (e) {
        onStateChange?.('error')
      }
    })
  }

  client.onWebSocketClose = () => onStateChange?.('offline')
  client.onStompError = () => onStateChange?.('offline')
  client.onWebSocketError = () => onStateChange?.('offline')

  client.activate()

  return {
    close() {
      client.deactivate()
    }
  }
}
