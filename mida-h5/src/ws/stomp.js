import { Client } from '@stomp/stompjs'
import SockJS from 'sockjs-client'

const WS_BASE = import.meta.env.VITE_WS_BASE || ''
const NATIVE_WS = String(import.meta.env.VITE_API_MODE || '').toLowerCase() === 'hybrid'

function resolveWsUrl() {
  if (WS_BASE) return `${WS_BASE.replace(/\/$/, '')}/ws`
  return `${window.location.origin}/ws`
}

function resolveNativeWsUrl(token) {
  const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
  const base = WS_BASE
    ? WS_BASE.replace(/^http/, 'ws').replace(/\/$/, '')
    : `${protocol}//${window.location.host}`
  return `${base}/ws?token=${encodeURIComponent(token || '')}`
}

export function createChatSocket({ token, onMessage, onCardUpdate, onStateChange }) {
  const options = {
    connectHeaders: { Authorization: `Bearer ${token}` },
    reconnectDelay: 5000,
    heartbeatIncoming: 10000,
    heartbeatOutgoing: 10000,
    debug: () => {}
  }
  if (NATIVE_WS) {
    // 后端是原生 STOMP 端点 /ws，不是 SockJS；浏览器原生 WebSocket 用 query 传 token。
    options.brokerURL = resolveNativeWsUrl(token)
  } else {
    options.webSocketFactory = () => new SockJS(resolveWsUrl())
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
