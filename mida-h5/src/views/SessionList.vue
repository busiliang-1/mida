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
                <span class="session-item__name">{{ title(item) }}</span>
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
import { getSession, listMessages, listSessions } from '@/api/im'
import { getUserCard, getUserHomepage } from '@/api/auth'
import { listFriends } from '@/api/friend'
import { normalizeMatch } from '@/utils/friendList'
import { ensureLocalThreads, isRealSessionId, listLocalThreads } from '@/utils/localChat'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const listRef = ref(null)
const userStore = useUserStore()

async function fetchPage({ cursor, size }) {
  let local = []
  // 真实会话走后端；搭子因为没有建会话接口，用本地会话补进消息列表。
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
  const list = (page?.list || [])
  // 后端会话列表不带最后一条消息和对方昵称，这里补一次，列表才有内容预览和名字。
  const enriched = await Promise.all(
    list.map(async (item) => {
      let next = item
      if (!next.lastMessage) {
        try {
          const messages = await listMessages({ sessionId: item.sessionId, size: 1 })
          next = { ...next, lastMessage: messages?.list?.[0] || null }
        } catch (e) {
          // 消息拉不到仍展示会话
        }
      }
      if (Number(next.type) === 1 && !next.peerId) {
        try {
          const detail = await getSession(next.sessionId)
          const peer = (detail?.members || []).find(
            (member) => String(member.userId) !== String(userStore.userId || '')
          )
          if (peer?.userId) {
            let card = null
            try {
              const data = await getUserCard(peer.userId)
              card = data?.card ?? data
            } catch (e) {
              card = null
            }
            let homepage = null
            if (!card?.nickname) {
              try {
                const data = await getUserHomepage(peer.userId)
                homepage = data?.homepage ?? data
              } catch (e) {
                homepage = null
              }
            }
            next = {
              ...next,
              peerId: String(peer.userId),
              target: {
                userId: String(peer.userId),
                nickname: card?.nickname || homepage?.nickname || peer.nickname || `用户 ${peer.userId}`,
                avatarUrl: card?.avatarUrl || homepage?.avatarUrl || ''
              }
            }
          }
        } catch (e) {
          // 非成员或旧会话，按原样展示
        }
      }
      return next
    })
  )
  return { ...page, list: [...local, ...enriched] }
}

function title(item) {
  const single = Number(item.type) === 1
  if (single && item.target?.nickname) return item.target.nickname
  return item.title || item.target?.nickname || (Number(item.type) === 2 ? '搭子群聊' : `会话 ${item.sessionId}`)
}

function badge(item) {
  const count = Number(item.unreadCount ?? item.unread ?? 0)
  return count > 0 ? count : ''
}

function lastText(item) {
  const last = item.lastMessage || {}
  if (!last.content && !last.contentType) {
    return item.local ? '还没聊过，发个消息打个招呼' : '暂无消息'
  }
  if (last.contentType === 3 || last.contentType === '3') return '[卡片] 点开查看'
  if (last.contentType === 2 || last.contentType === '2') return '[图片]'
  const text = last.content || item.lastMessageText || ''
  return text || '暂无消息'
}

function timeText(item) {
  const value = item.lastMessage?.createdAt || item.lastMessageAt || item.updatedAt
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
