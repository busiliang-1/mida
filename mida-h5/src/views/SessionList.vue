<template>
  <div class="page sessions">
    <van-nav-bar title="消息" fixed placeholder />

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
import { useUserStore } from '@/stores/user'

const router = useRouter()
const listRef = ref(null)
const userStore = useUserStore()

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
  return { ...page, list: [...local, ...(page?.list || [])] }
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
  const content = item.lastContent
  if (!content && !item.lastSenderId) {
    return '还没聊过，发个消息打个招呼'
  }
  const text = content || '[卡片] 点开查看'
  if (!item.lastSenderId) {
    return text
  }
  const selfId = String(userStore.userId || '')
  if (String(item.lastSenderId) === selfId) {
    return `我：${text}`
  }
  const who = item.lastSenderNickname || title(item)
  return `${who}：${text}`
}

function timeText(item) {
  const value = item.lastActiveTime || item.lastMessage?.createdAt || item.updatedAt
  if (!value) return ''
  return String(value).replace('T', ' ').slice(5, 16)
}
</script>

<style scoped>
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
