<template>
  <div class="app-shell" :class="{ 'app-shell--plain': plainLayout }">
    <AppSidebar v-if="!plainLayout" />
    <div class="app-shell__main">
      <router-view />
    </div>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showNotify } from 'vant'
import AppSidebar from '@/components/AppSidebar.vue'
import { createChatSocket } from '@/ws/stomp'
import { listSessions } from '@/api/im'
import { getAccessToken } from '@/utils/token'
import { useUserStore } from '@/stores/user'
import { useMessageStore } from '@/stores/messages'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const messageStore = useMessageStore()
// 登录页等「无壳」页面：不渲染左侧导航，也不给正文留导航宽度
const plainLayout = computed(() => Boolean(route.meta?.plain))

let socket = null
let socketToken = ''

function closeSocket() {
  if (socket) {
    socket.close()
    socket = null
  }
  socketToken = ''
}

function messagePreview(body) {
  // 收款回执只是一句状态，不要拿"[卡片] 点开查看"糊弄
  if (Number(body?.cardType) === 4) {
    return '已收款'
  }
  if (Number(body?.contentType) === 2 || body?.cardType) {
    return '[卡片] 点开查看'
  }
  const text = String(body?.content || '').replace(/\s+/g, ' ').trim()
  if (!text) return '发来一条消息'
  return text.length > 28 ? `${text.slice(0, 28)}…` : text
}

function onIncoming(payload) {
  const body = payload?.message ? payload.message : payload
  if (!body) return
  const selfId = String(userStore.userId || '')
  if (body.senderId && String(body.senderId) === selfId) return

  const sessionId = String(body.sessionId || payload?.sessionId || '')
  // 正在这个会话里聊天，气泡已经自己更新，不用再弹一条
  if (route.name === 'chat' && String(route.params.id || '') === sessionId) return

  messageStore.bump()
  const who = body.senderNickname || '好友'
  showNotify({
    type: 'primary',
    message: `${who}：${messagePreview(body)}`,
    duration: 3200,
    onClick: () => {
      if (sessionId) router.push(`/chat/${sessionId}`)
    }
  })
}

function ensureSocket() {
  const token = getAccessToken()
  if (!token) {
    closeSocket()
    return
  }
  if (socket && socketToken === token) return
  closeSocket()
  socketToken = token
  socket = createChatSocket({
    token,
    onMessage: onIncoming,
    onStateChange: () => {}
  })
}

async function loadUnread() {
  if (!getAccessToken()) return
  try {
    const page = await listSessions({ size: 50 })
    const total = (page?.list || []).reduce((sum, item) => sum + Number(item.unreadCount || 0), 0)
    messageStore.setUnread(total)
  } catch (e) {
    // 未读数拿不到不影响页面使用
  }
}

onMounted(() => {
  ensureSocket()
  loadUnread()
})

watch(
  () => route.fullPath,
  () => {
    ensureSocket()
    if (route.name === 'sessions' || route.name === 'chat') messageStore.reset()
  }
)

onBeforeUnmount(closeSocket)
</script>

<style scoped>
.app-shell {
  min-height: 100vh;
  max-width: var(--mida-shell-width);
  margin: 0 auto;
  background: var(--mida-bg);
  position: relative;
}

.app-shell__main {
  min-height: 100vh;
}

/* 桌面端：左侧固定导航，正文让出导航宽度；移动端保持原有单列布局 */
@media (min-width: 1024px) {
  .app-shell {
    padding-left: 232px;
  }

  /* 登录页：去掉左侧留白，让登录卡片居中 */
  .app-shell.app-shell--plain {
    padding-left: 0;
  }
}

@media (min-width: 760px) and (max-width: 1023px) {
  .app-shell {
    box-shadow: 0 0 0 1px rgba(31, 35, 41, 0.05), 0 24px 70px rgba(31, 35, 41, 0.13);
  }

  .app-shell.app-shell--plain {
    box-shadow: none;
  }
}
</style>
