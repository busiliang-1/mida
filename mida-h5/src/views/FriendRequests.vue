<template>
  <div class="page friend-requests">
    <van-nav-bar title="搭子申请" left-arrow fixed placeholder @click-left="router.back()">
      <template #right>
        <span class="friend-requests__link" @click="router.push('/friends')">我的搭子</span>
      </template>
    </van-nav-bar>

    <div class="section">
      <p class="muted friend-requests__tip">
        别人加你为搭子会出现在这里。点“同意”就直接成为搭子，还会自动开好会话，不用再回头加对方。
      </p>
    </div>

    <div class="section">
      <van-loading v-if="loading" class="friend-requests__loading" size="20">加载中…</van-loading>
      <van-empty v-else-if="!rows.length" description="暂时没有新的搭子申请" />
      <div v-else class="card request-list">
        <div v-for="item in rows" :key="item.requesterId" class="request-row">
          <UserAvatar :src="item.avatarUrl || ''" :name="item.nickname" :size="46" />
          <div class="request-row__main">
            <div class="request-row__name">
              <span>{{ item.nickname || `用户 ${item.requesterId}` }}</span>
              <van-tag v-if="item.authLevel" size="mini" plain type="primary">L{{ item.authLevel }}</van-tag>
            </div>
            <div class="muted request-row__sub">请求加你为搭子{{ timeText(item.createdAt) }}</div>
          </div>
          <div class="request-row__actions">
            <van-button
              size="mini"
              round
              plain
              :disabled="Boolean(busy)"
              :loading="busy === `reject-${item.requesterId}`"
              @click="onReject(item)"
            >
              拒绝
            </van-button>
            <van-button
              size="mini"
              round
              type="primary"
              :disabled="Boolean(busy)"
              :loading="busy === `accept-${item.requesterId}`"
              @click="onAccept(item)"
            >
              同意
            </van-button>
          </div>
        </div>
      </div>
    </div>

    <TabBar />
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showToast } from 'vant'
import TabBar from '@/components/TabBar.vue'
import UserAvatar from '@/components/UserAvatar.vue'
import { acceptFriendRequest, listFriendRequests, rejectFriendRequest } from '@/api/friend'
import { shortTimeText } from '@/utils/time'

const router = useRouter()
const rows = ref([])
const loading = ref(false)
const busy = ref('')

onMounted(load)

async function load() {
  loading.value = true
  try {
    const list = await listFriendRequests()
    rows.value = Array.isArray(list) ? list : []
  } catch (e) {
    rows.value = []
  } finally {
    loading.value = false
  }
}

function timeText(value) {
  const text = shortTimeText(value)
  return text ? ` · ${text}` : ''
}

async function onAccept(item) {
  if (busy.value) return
  busy.value = `accept-${item.requesterId}`
  try {
    const data = await acceptFriendRequest(item.requesterId)
    rows.value = rows.value.filter((row) => String(row.requesterId) !== String(item.requesterId))
    showToast('已通过，你们现在是搭子了')
    if (data?.sessionId) {
      router.replace(`/chat/${data.sessionId}`)
    } else {
      router.push('/friends')
    }
  } catch (e) {
    // 错误提示由请求层统一处理
  } finally {
    busy.value = ''
  }
}

async function onReject(item) {
  if (busy.value) return
  busy.value = `reject-${item.requesterId}`
  try {
    await rejectFriendRequest(item.requesterId)
    rows.value = rows.value.filter((row) => String(row.requesterId) !== String(item.requesterId))
    showToast('已拒绝')
  } catch (e) {
    // 错误提示由请求层统一处理
  } finally {
    busy.value = ''
  }
}
</script>

<style scoped>
.friend-requests__link {
  color: var(--mida-primary);
  font-size: 13px;
}

.friend-requests__tip {
  margin: 0 4px;
  line-height: 1.6;
}

.friend-requests__loading {
  padding: 24px 0;
  text-align: center;
}

.request-list {
  padding: 0;
}

.request-row {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 14px;
}

.request-row + .request-row {
  border-top: 1px solid var(--mida-line, #f0f0f0);
}

.request-row__main {
  flex: 1;
  min-width: 0;
}

.request-row__name {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 15px;
  font-weight: 600;
}

.request-row__sub {
  margin-top: 4px;
  font-size: 12px;
}

.request-row__actions {
  display: flex;
  gap: 8px;
  flex: none;
}
</style>
