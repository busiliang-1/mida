<template>
  <div class="page sessions">
    <van-nav-bar title="消息" fixed placeholder>
      <!-- QQ 那套：右上角 + 号收口"建群 / 加人"，不占列表空间 -->
      <template #right>
        <van-icon name="plus" size="20" class="sessions__plus" @click="menuShow = true" />
      </template>
    </van-nav-bar>

    <div class="section">
      <CursorList ref="listRef" :fetcher="fetchPage" row-key="sessionId" empty-text="还没有会话，先从需求或匹配里开聊">
        <template #item="{ item }">
          <div class="card session-item" @click="router.push(`/chat/${item.sessionId}`)">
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
                  {{ title(item) }}
                  <!-- 未互关（单向关注或都没关注）标陌生人，避免把陌生人当成搭子 -->
                  <van-tag v-if="isStranger(item)" size="mini" plain type="warning">陌生人</van-tag>
                </span>
                <span class="muted">{{ timeText(item) }}</span>
              </div>
              <div class="session-item__bottom">
                <span class="session-item__last">{{ lastText(item) }}</span>
                <van-tag v-if="Number(item.type) === 2" size="mini" plain>{{ item.memberCount || 0 }} 人</van-tag>
              </div>
            </div>
          </div>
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
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import CursorList from '@/components/CursorList.vue'
import TabBar from '@/components/TabBar.vue'
import UserAvatar from '@/components/UserAvatar.vue'
import { listSessions } from '@/api/im'
import { listFriends } from '@/api/friend'
import { normalizeMatch } from '@/utils/friendList'
import { ensureLocalThreads, isRealSessionId, listLocalThreads } from '@/utils/localChat'
import { shortTimeText } from '@/utils/time'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const listRef = ref(null)
const userStore = useUserStore()
const menuShow = ref(false)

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

async function fetchPage({ cursor, size }) {
  let local = []
  // 搭子没有真正的会话记录，用本地会话补进消息列表（真实会话走接口）
  if (!cursor) {
    try {
      const friends = await listFriends({ size: 50 })
      const rows = (friends?.list || []).map((item) => normalizeMatch(item))
      ensureLocalThreads(rows.filter((item) => !isRealSessionId(item.sessionId)))
    } catch (e) {
      // 好友接口不可用时不影响真实会话展示
    }
    local = listLocalThreads()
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
  return { ...page, list: [...merged, ...rows] }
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
  const text = content || '[卡片] 点开查看'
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
.sessions__plus {
  color: var(--mida-text);
  padding: 4px;
}

.session-item {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 14px;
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

.session-item__name {
  font-size: 15px;
  font-weight: 600;
  max-width: 60%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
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
