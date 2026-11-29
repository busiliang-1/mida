<template>
  <div class="page friend-add">
    <van-nav-bar title="添加搭子" left-arrow fixed placeholder @click-left="router.back()">
      <template #right>
        <span class="friend-add__link" @click="router.push('/friends')">我的搭子</span>
      </template>
    </van-nav-bar>

    <div class="section">
      <van-search
        v-model="keyword"
        shape="round"
        placeholder="搜索昵称或用户 ID"
        background="transparent"
      />
      <p class="muted friend-add__tip">
        从附近的人里加搭子。已是搭子的人会灰掉；对方也加你后，会出现在“我的搭子”里。
      </p>
    </div>

    <div class="section">
      <CursorList
        :fetcher="fetchPage"
        :filter="matchKeyword"
        filtered-empty-text="附近没有这个人，换个昵称试试"
        row-key="userId"
        empty-text="附近暂时没有人，先上报定位或扩大半径"
      >
        <template #item="{ item }">
          <div class="card friend-row">
            <div class="friend-row__avatar">{{ (item.nickname || '觅').slice(0, 1) }}</div>
            <div class="friend-row__main">
              <div class="friend-row__name">
                <span>{{ item.nickname || item.userId }}</span>
                <van-tag v-if="item.authLevel" size="mini" plain type="primary">L{{ item.authLevel }}</van-tag>
              </div>
              <div class="muted friend-row__sub">
                {{ genderText(item.gender) }} · {{ item.distance || '附近' }}
              </div>
              <div v-if="item.signature" class="muted friend-row__sign">{{ item.signature }}</div>
            </div>
            <van-button
              size="mini"
              round
              :plain="!isFriendItem(item)"
              type="primary"
              :disabled="isFriendItem(item) || hasSent(item)"
              :loading="sending === String(item.userId)"
              @click="onAdd(item)"
            >
              {{ buttonLabel(item) }}
            </van-button>
          </div>
        </template>
      </CursorList>
    </div>

    <div class="section friend-add__footer">
      <van-button block round plain type="primary" icon="friends-o" @click="router.push('/swipe')">
        去滑卡认识更多人
      </van-button>
    </div>

    <TabBar />
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showDialog, showToast } from 'vant'
import CursorList from '@/components/CursorList.vue'
import TabBar from '@/components/TabBar.vue'
import { addFriend, listFriends } from '@/api/friend'
import { nearbyUsers } from '@/api/match'
import { filterFriends, isFriend, normalizeMatch } from '@/utils/friendList'
import { addFriendRequest, clearFriendRequest, loadFriendRequests } from '@/utils/friendRequests'

const router = useRouter()
const keyword = ref('')
const friends = ref([])
const requests = ref(loadFriendRequests())
const sending = ref('')

const GENDER = { 1: '男', 2: '女', 0: '未设置' }

onMounted(loadFriends)

async function loadFriends() {
  try {
    const page = await listFriends({ size: 50 })
    friends.value = (page?.list || []).map(normalizeMatch)
  } catch (e) {
    friends.value = []
  }
}

function fetchPage({ cursor, size }) {
  return nearbyUsers({ radius: 10000, cursor, size })
}

function matchKeyword(item) {
  return filterFriends([item], keyword.value).length > 0
}

function genderText(value) {
  return GENDER[Number(value)] || '未设置'
}

function isFriendItem(item) {
  return isFriend(friends.value, item.userId)
}

function hasSent(item) {
  return requests.value.some((row) => String(row.userId) === String(item.userId))
}

function buttonLabel(item) {
  if (isFriendItem(item)) return '已是搭子'
  if (hasSent(item)) return '已发送'
  return '加搭子'
}

async function onAdd(item) {
  if (isFriendItem(item) || hasSent(item)) return
  sending.value = String(item.userId)
  try {
    const data = await addFriend(item.userId)
    if (data?.matched) {
      friends.value = [
        ...friends.value,
        normalizeMatch({
          userId: item.userId,
          nickname: item.nickname,
          authLevel: item.authLevel,
          sessionId: data.sessionId,
          matchId: data.matchId
        })
      ]
      requests.value = clearFriendRequest(item.userId)
      try {
        await showDialog({
          title: '你们成为搭子了',
          message: '对方也加了你，现在可以打招呼了',
          confirmButtonText: data.sessionId ? '去聊天' : '知道了'
        })
        if (data.sessionId) router.push(`/chat/${data.sessionId}`)
      } catch (e) {
        // 用户关掉弹窗，留在列表
      }
      return
    }
    requests.value = addFriendRequest({ userId: item.userId, nickname: item.nickname })
    showToast('已发送搭子申请，等对方回应')
  } catch (e) {
    // 错误提示由请求层统一处理
  } finally {
    sending.value = ''
  }
}
</script>

<style scoped>
.friend-add__link {
  color: var(--mida-primary);
  font-size: 13px;
}

.friend-add__tip {
  margin: 0 4px;
  line-height: 1.6;
}

.friend-row {
  display: flex;
  align-items: center;
  gap: 12px;
}

.friend-row__avatar {
  width: 44px;
  height: 44px;
  border-radius: 50%;
  background: #ffe7d9;
  color: #ff7a45;
  font-weight: 600;
  display: flex;
  align-items: center;
  justify-content: center;
}

.friend-row__main {
  flex: 1;
  min-width: 0;
}

.friend-row__name {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 15px;
  font-weight: 600;
}

.friend-row__sub {
  margin-top: 3px;
  font-size: 12px;
}

.friend-row__sign {
  margin-top: 3px;
  font-size: 12px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.friend-add__footer {
  padding-bottom: 12px;
}
</style>
