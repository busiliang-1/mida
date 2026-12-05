<template>
  <div class="page sessions">
    <van-nav-bar title="消息" fixed placeholder>
      <!-- QQ 那套：右上角 + 号收口"建群 / 加人"，不占列表空间 -->
      <template #right>
        <van-icon name="plus" size="20" class="sessions__plus" @click="menuShow = true" />
      </template>
    </van-nav-bar>

    <div class="section">
      <div class="card notice-entry" @click="router.push('/friends/requests')">
        <span class="notice-entry__icon notice-entry__icon--friend">搭</span>
        <div class="notice-entry__body">
          <div class="notice-entry__title">搭子申请</div>
          <div class="muted">{{ requestCount ? `有 ${requestCount} 个人加你，点同意直接成为搭子` : '别人加你为搭子会出现在这里，点同意就行' }}</div>
        </div>
        <van-badge v-if="requestCount" :content="requestCount" :max="99" />
        <van-icon name="arrow" class="muted" />
      </div>

      <div class="card notice-entry" @click="router.push('/notifications')">
        <span class="notice-entry__icon">通</span>
        <div class="notice-entry__body">
          <div class="notice-entry__title">系统通知</div>
          <div class="muted">举报处置结果、平台处理结果都发在这里</div>
        </div>
        <van-badge v-if="unread" :content="unread" :max="99" />
        <van-icon name="arrow" class="muted" />
      </div>

      <CursorList ref="listRef" :fetcher="fetchPage" row-key="sessionId" empty-text="还没有会话，先从需求或匹配里开聊">
        <template #item="{ item }">
          <van-swipe-cell class="session-swipe">
          <div
            class="card session-item"
            :class="{ 'is-pinned': isPinned(item) }"
            @click="openSession(item)"
          >
            <van-badge :content="badge(item)" :max="99">
              <UserAvatar
                :src="item.target?.avatarUrl || item.avatarUrl || ''"
                :name="title(item)"
                :size="46"
                :icon="Number(item.type) === 2 ? 'friends-o' : ''"
              />
            </van-badge>
            <div class="session-item__main">
              <div class="session-item__top">
                <span class="session-item__name">
                  <van-icon v-if="isPinned(item)" name="back-top" class="session-item__pin" />{{ title(item) }}
                  <!-- 未互关（单向关注或都没关注）标陌生人，避免把陌生人当成搭子 -->
                  <van-tag v-if="isStranger(item)" size="mini" plain type="warning">陌生人</van-tag>
                  <van-tag v-if="isMuted(item)" size="mini" plain class="session-item__mute">免打扰</van-tag>
                </span>
                <span class="session-item__meta">
                  <span class="muted">{{ timeText(item) }}</span>
                </span>
              </div>
              <div class="session-item__bottom">
                <span class="session-item__last">{{ lastText(item) }}</span>
                <van-tag v-if="Number(item.type) === 2" size="mini" plain>{{ item.memberCount || 0 }} 人</van-tag>
              </div>
            </div>
          </div>
          <template #right>
            <button class="session-swipe__del" type="button" @click.stop="removeSession(item)">
              删除
            </button>
          </template>
          </van-swipe-cell>
        </template>
      </CursorList>
    </div>

    <van-action-sheet
      v-model:show="menuShow"
      :actions="menuActions"
      cancel-text="取消"
      @select="onMenuSelect"
    />

    <TabBar />
  </div>
</template>

<script setup>
import { ref, onMounted, watch } from 'vue'
import { useRouter } from 'vue-router'
import { showConfirmDialog, showToast } from 'vant'
import CursorList from '@/components/CursorList.vue'
import TabBar from '@/components/TabBar.vue'
import UserAvatar from '@/components/UserAvatar.vue'
import { listSessions } from '@/api/im'
import { getUnreadCount } from '@/api/notify'
import { listFriendRequests } from '@/api/friend'
import { clearedAtOf, hideSession, isHiddenSession, isMuted as mutedOf, isPinned as pinnedOf } from '@/utils/chatPrefs'
import { listLocalMessages, listLocalThreads } from '@/utils/localChat'
import { resolveChatPath, chatErrorMessage } from '@/utils/openChat'
import { shortTimeText } from '@/utils/time'
import { useUserStore } from '@/stores/user'
import { useMessageStore } from '@/stores/messages'

const router = useRouter()
const listRef = ref(null)
const userStore = useUserStore()
const messageStore = useMessageStore()
const menuShow = ref(false)
const unread = ref(0)
const requestCount = ref(0)

onMounted(async () => {
  try {
    unread.value = Number(await getUnreadCount()) || 0
  } catch (e) {
    unread.value = 0
  }
  try {
    const requests = await listFriendRequests()
    requestCount.value = Array.isArray(requests) ? requests.length : 0
  } catch (e) {
    requestCount.value = 0
  }
})

// 删掉的会话如果来了新消息，实时刷新列表，让它重新出现
watch(
  () => messageStore.lastIncomingAt,
  (value) => {
    if (value) listRef.value?.refresh()
  }
)

const menuActions = [
  { name: '发起群聊', subname: '选择搭子，建群后你就是群主', value: 'group' },
  { name: '添加搭子', subname: '按昵称或 ID 搜人', value: 'friend' }
]

function onMenuSelect(action) {
  menuShow.value = false
  if (action.value === 'group') {
    router.push('/sessions/create-group')
    return
  }
  if (action.value === 'friend') {
    router.push('/friends/add')
  }
}

async function openSession(item) {
  if (!item.local) {
    router.push(`/chat/${item.sessionId}`)
    return
  }
  // 老版本留在本机的"本地会话"，点开时换成正真的后端会话，避免聊了半天对方收不到
  try {
    const path = await resolveChatPath({
      userId: item.peerId || item.target?.userId,
      sessionId: item.sessionId
    })
    router.push(path)
  } catch (e) {
    showToast(chatErrorMessage(e))
  }
}

async function fetchPage({ cursor, size }) {
  let local = []
  // 只展示真实会话；不再给没会话的搭子造"本地假会话"，否则消息发出去对方也收不到
  // 本地会话也要求真的聊过（有消息），一条都没聊的空壳不进消息列表
  if (!cursor) {
    local = listLocalThreads().filter((item) => listLocalMessages(item.sessionId).length > 0)
  }
  const page = await listSessions({ cursor, size })
  // 后端会话列表已带 peerNickname / lastContent / lastSenderId / stranger，
  // 之前为了补这些字段每个会话要再发 2-3 个请求，现在直接省掉。
  const rows = page?.list || []
  // 和真人已经有真实会话的，就别再塞一条本地搭子会话，否则同一个搭子在列表里出现两次
  const realPeers = new Set(
    rows
      .filter((item) => Number(item.type) === 1)
      .map((item) => String(item.peerUserId || item.peerId || item.target?.userId || ''))
      .filter(Boolean)
  )
  const merged = local.filter((item) => {
    const peer = String(item.peerId || item.target?.userId || '')
    return !peer || !realPeers.has(peer)
  })
  const list = [...merged, ...rows]
  // 置顶会话排前面；sort 是稳定排序，同组内仍保持后端给的时间顺序
  list.sort((a, b) => Number(pinnedOf(b.sessionId)) - Number(pinnedOf(a.sessionId)))
  // 本地删掉的会话先不展示；对方再发消息、最后活跃时间晚于删除时间后会自动回来
  return { ...page, list: list.filter((item) => !isHidden(item)) }
}

function activityAt(item) {
  const raw = item.lastActiveTime ?? item.updatedAt ?? item.lastMessage?.createdAt ?? ''
  if (typeof raw === 'number') return raw
  const time = Date.parse(String(raw).replace(' ', 'T'))
  return Number.isFinite(time) ? time : 0
}

function isHidden(item) {
  return isHiddenSession(item.sessionId, activityAt(item))
}

async function removeSession(item) {
  const name = title(item)
  const ok = await showConfirmDialog({
    title: '删除会话',
    message: `「${name}」会从你的消息列表里消失，聊天记录还在；对方再发消息会重新出现。`,
    confirmButtonText: '删除',
    confirmButtonColor: '#ee0a24'
  }).then(() => true).catch(() => false)
  if (!ok) return
  hideSession(item.sessionId)
  showToast('已从消息列表删除')
  await listRef.value?.refresh()
}

function isPinned(item) {
  return pinnedOf(item.sessionId)
}

function isMuted(item) {
  return mutedOf(item.sessionId)
}

function title(item) {
  if (Number(item.type) === 2) {
    return item.name || item.title || '群聊'
  }
  return item.peerNickname || item.target?.nickname || `用户 ${item.peerUserId || item.sessionId}`
}

function isStranger(item) {
  // 群聊不判陌生人；单聊看后端算好的互关结果
  return Number(item.type) === 1 && item.stranger === true
}

function badge(item) {
  const count = Number(item.unreadCount ?? item.unread ?? 0)
  return count > 0 ? count : ''
}

/** 列表里要能看出最后一句是谁说的：自己发的加"我："，别人发的加对方昵称 */
function lastText(item) {
  if (item.local) {
    return '还没聊过，发个消息打个招呼'
  }
  // 真实接口给 lastContent/lastSenderId，Mock 会话只有 lastMessage，两套都要认
  const content = item.lastContent || item.lastMessage?.content
  const senderId = item.lastSenderId || item.lastMessage?.senderId
  // 卡片消息 content 为空，但 lastMessage 存在 —— 不能再显示"还没聊过"
  const hasMessage = Boolean(content) || Boolean(senderId)
    || item.lastContent != null || item.lastMessage != null
  if (!hasMessage) {
    return '还没聊过，发个消息打个招呼'
  }
  const text = content === '[收款]' ? '已收款' : content || '[卡片] 点开查看'
  // 本地清空过聊天记录，且最后一条早于清空时间，就显示空态而不是旧内容
  const clearedAt = clearedAtOf(item.sessionId)
  const lastTime = String(item.lastActiveTime || item.lastMessage?.createdAt || item.updatedAt || '')
  // lastActiveTime 在真实后端是毫秒时间戳，只有字符串时间才直接比大小
  const comparable = lastTime.includes('-') ? lastTime : ''
  if (clearedAt && (!comparable || comparable < clearedAt)) {
    return '聊天记录已清空'
  }
  if (!senderId) {
    return text
  }
  const selfId = String(userStore.userId || '')
  if (String(senderId) === selfId) {
    return `我：${text}`
  }
  const who = item.lastSenderNickname || title(item)
  return `${who}：${text}`
}

function timeText(item) {
  // lastActiveTime 在真实后端是毫秒时间戳，本地会话是字符串，统一交给 shortTimeText
  return shortTimeText(item.lastActiveTime || item.lastMessage?.createdAt || item.updatedAt)
}
</script>

<style scoped>
.notice-entry {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 14px;
  margin-bottom: 12px;
}

.notice-entry__icon {
  flex: 0 0 auto;
  width: 40px;
  height: 40px;
  border-radius: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(135deg, #ffb08a, #ff5a1f);
  color: #fff;
  font-size: 15px;
  font-weight: 700;
}

.notice-entry__icon--friend {
  background: linear-gradient(135deg, #ffd08a, #ff9f1c);
}

.notice-entry__body {
  flex: 1 1 auto;
  min-width: 0;
}

.notice-entry__title {
  font-size: 14px;
  font-weight: 600;
  color: var(--mida-text);
}

.sessions__plus {
  color: var(--mida-text);
  padding: 4px;
}

.session-item {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 14px;
  transition: transform 0.18s ease, box-shadow 0.18s ease, border-color 0.18s ease;
}

/* 左滑出删除，替代常驻垃圾桶，避免误触 */
.session-swipe {
  display: block;
  border-radius: var(--mida-radius);
  overflow: hidden;
}

.session-swipe__del {
  height: 100%;
  min-width: 78px;
  border: 0;
  background: #f04438;
  color: #fff;
  font-size: 14px;
  cursor: pointer;
}

/* 置顶会话给一条左侧色条，比小图标更容易一眼扫到 */
.session-item.is-pinned {
  box-shadow: inset 3px 0 0 var(--mida-primary), var(--mida-shadow);
}

/* 桌面端：会话列表收窄居中，行高放大成邮件列表观感 */
@media (min-width: 1024px) {
  .sessions .section {
    max-width: var(--mida-chat-width);
    margin: 0 auto;
    padding: 20px 0 40px;
  }

  .session-item {
    padding: 15px 18px;
  }

  .session-item:hover {
    transform: translateY(-1px);
    border-color: rgba(255, 122, 69, 0.2);
    box-shadow: 0 12px 26px rgba(31, 35, 41, 0.09);
  }
}

.session-item__main {
  flex: 1;
  min-width: 0;
}

.session-item__top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.session-item__meta {
  display: flex;
  align-items: center;
  gap: 4px;
  flex: none;
}

.session-item__del {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  padding: 0;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: #a9aeb8;
  cursor: pointer;
  opacity: 0.65;
  transition: opacity 0.15s ease, color 0.15s ease, background 0.15s ease;
}

.session-item:hover .session-item__del,
.session-item__del:focus-visible {
  opacity: 1;
}

.session-item__del:hover {
  color: #ee0a24;
  background: #fff1f0;
}

@media (hover: none) {
  .session-item__del {
    opacity: 0.9;
  }
}

.session-item__name {
  font-size: 15px;
  font-weight: 600;
  max-width: 60%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.session-item__pin {
  margin-right: 3px;
  font-size: 12px;
  color: var(--mida-primary);
  vertical-align: -1px;
}

.session-item__mute {
  margin-left: 4px;
  flex: none;
}

.session-item__bottom {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-top: 4px;
}

.session-item__last {
  flex: 1;
  font-size: 12px;
  color: #86909c;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
