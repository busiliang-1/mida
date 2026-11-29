<template>
  <van-popup
    :show="show"
    position="bottom"
    round
    teleport="body"
    :duration="0"
    :class="['share-popup', { 'share-popup--open': show }]"
    @update:show="(value) => emit('update:show', value)"
  >
    <div class="share-sheet">
      <div class="share-sheet__head">
        <div>
          <div class="share-sheet__title">分享给搭子</div>
          <div class="share-sheet__sub">选一个搭子，直接把需求发进聊天</div>
        </div>
        <van-icon name="cross" class="share-sheet__close" @click="close" />
      </div>

      <div v-if="loading" class="share-sheet__state">
        <van-loading size="18" /> 正在加载搭子
      </div>
      <div v-else-if="!friends.length" class="share-sheet__state">
        还没有搭子，先去「搭子」页加一个
      </div>
      <div v-else class="share-sheet__list">
        <button
          v-for="friend in friends"
          :key="friend.userId"
          type="button"
          class="share-sheet__friend"
          @click="sendToFriend(friend)"
        >
          <UserAvatar :src="friend.avatarUrl || ''" :name="friend.nickname" :size="42" />
          <div class="share-sheet__friend-main">
            <span class="share-sheet__friend-name">{{ friend.nickname }}</span>
            <span class="share-sheet__friend-sub">点击发送这条需求</span>
          </div>
          <span class="share-sheet__send">发送</span>
        </button>
      </div>

      <button type="button" class="share-sheet__copy" @click="copyLink">
        <van-icon name="link-o" />
        复制链接，发给其他朋友
      </button>
    </div>
  </van-popup>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { showSuccessToast, showToast } from 'vant'
import UserAvatar from './UserAvatar.vue'
import { listFriends } from '@/api/friend'
import { sendMessage } from '@/api/im'
import { normalizeMatch } from '@/utils/friendList'
import { useUserStore } from '@/stores/user'
import {
  appendLocalMessage,
  ensureLocalThread,
  isRealSessionId
} from '@/utils/localChat'

const props = defineProps({
  show: { type: Boolean, default: false },
  title: { type: String, default: '' },
  subtitle: { type: String, default: '' },
  route: { type: String, default: '' }
})

const emit = defineEmits(['update:show', 'shared'])
const userStore = useUserStore()
const friends = ref([])
const loading = ref(false)
const loaded = ref(false)

const selfId = computed(() => String(userStore.userId || ''))
const fullLink = computed(() => {
  const base = `${window.location.origin}${window.location.pathname}`
  return `${base}#${props.route}`
})

function close() {
  emit('update:show', false)
}

async function loadFriends() {
  if (loaded.value) return
  loading.value = true
  try {
    const page = await listFriends({ size: 50 })
    friends.value = (page?.list || []).map((item) => normalizeMatch(item))
    loaded.value = true
  } catch (e) {
    friends.value = []
  } finally {
    loading.value = false
  }
}

function makeClientMsgId() {
  if (typeof crypto !== 'undefined' && crypto.randomUUID) return crypto.randomUUID()
  return `c-${Date.now()}-${Math.random().toString(16).slice(2, 8)}`
}

function contentText() {
  const lines = [`【需求分享】${props.title || '搭子需求'}`]
  if (props.subtitle) lines.push(props.subtitle)
  return lines.join('\n')
}

async function sendToFriend(friend) {
  const text = contentText()
  if (isRealSessionId(friend.sessionId)) {
    try {
      await sendMessage({
        sessionId: String(friend.sessionId),
        clientMsgId: makeClientMsgId(),
        contentType: 1,
        content: text
      })
      showSuccessToast(`已发送给 ${friend.nickname}`)
      close()
      emit('shared', friend)
      return
    } catch (e) {
      showToast('真实会话发送失败，已改为发到本地搭子会话')
    }
  }
  const thread = ensureLocalThread(friend)
  appendLocalMessage(thread.sessionId, {
    senderId: selfId.value,
    contentType: 1,
    content: text,
    link: props.route,
    shareTitle: props.title
  })
  showSuccessToast(`已发送给 ${friend.nickname}`)
  close()
  emit('shared', friend)
}

async function copyLink() {
  try {
    await navigator.clipboard.writeText(fullLink.value)
    showSuccessToast('链接已复制')
  } catch (e) {
    showToast('复制失败，可手动复制地址栏链接')
  }
}

watch(
  () => props.show,
  (value) => {
    if (value) loadFriends()
  }
)
</script>

<style scoped>
.share-popup--open {
  transform: translateY(0) !important;
}

.share-sheet {
  padding: 18px 18px calc(18px + env(safe-area-inset-bottom));
}

.share-sheet__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
}

.share-sheet__title {
  font-size: 17px;
  font-weight: 600;
  letter-spacing: 0.2px;
}

.share-sheet__sub {
  margin-top: 4px;
  font-size: 12px;
  color: var(--mida-text-weak);
}

.share-sheet__close {
  padding: 4px;
  color: #a9afb8;
  font-size: 18px;
}

.share-sheet__state {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  min-height: 110px;
  color: var(--mida-text-weak);
  font-size: 13px;
}

.share-sheet__list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  max-height: 46vh;
  overflow: auto;
}

.share-sheet__friend {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
  padding: 10px 12px;
  border: 1px solid #f0f1f3;
  border-radius: 12px;
  background: #fff;
  font-family: inherit;
  text-align: left;
  cursor: pointer;
}

.share-sheet__friend:hover {
  background: #fffaf6;
  border-color: #ffe0cf;
}

.share-sheet__friend-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.share-sheet__friend-name {
  font-size: 14px;
  font-weight: 600;
  color: var(--mida-text);
}

.share-sheet__friend-sub {
  font-size: 11px;
  color: var(--mida-text-weak);
}

.share-sheet__send {
  flex: none;
  padding: 5px 11px;
  border-radius: 999px;
  background: #fff1e9;
  color: #e8590c;
  font-size: 12px;
}

.share-sheet__copy {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 5px;
  width: 100%;
  margin-top: 14px;
  padding: 11px 12px;
  border: none;
  border-radius: 12px;
  background: #f7f8fa;
  color: #4e5969;
  font-size: 13px;
  font-family: inherit;
  cursor: pointer;
}
</style>
