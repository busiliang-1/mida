<template>
  <!-- 收款确认不占一张卡：双方都在会话中间看一行小字就够了 -->
  <div v-if="receiptNotice" class="bubble-system">{{ receiptText }}</div>
  <!-- 撤回提示是系统提示，居中显示，但要写清是谁撤回的 -->
  <div v-else-if="recalled" class="bubble-system">{{ recallText }}</div>
  <div v-else class="bubble-row" :class="{ 'bubble-row--mine': mine }">
    <UserAvatar
      class="bubble-avatar"
      :src="avatarUrl"
      :name="avatarName"
      :size="34"
    />
    <div class="bubble-main">
      <div class="bubble" :class="{ 'bubble--card': Number(message.contentType) === 3 }">
        <template v-if="Number(message.contentType) === 3">
          <ChatCard :card-type="message.cardType" :biz-no="message.bizNo" />
        </template>
        <template v-else-if="Number(message.contentType) === 2">
          <van-image width="160" fit="cover" radius="6" :src="message.content" />
        </template>
        <template v-else>
          <span>{{ message.content }}</span>
          <button v-if="message.link" type="button" class="bubble-link" @click="$emit('open-link', message)">
            查看详情
            <van-icon name="arrow" />
          </button>
        </template>
      </div>
      <div class="bubble-meta">
        <span>{{ timeText }}</span>
        <span v-if="mine && !recalled" :class="statusClass">{{ statusText }}</span>
        <van-icon
          v-if="Number(message.status) === 2"
          name="replay"
          class="bubble-retry"
          @click="$emit('retry', message)"
        />
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import ChatCard from './ChatCard.vue'
import UserAvatar from './UserAvatar.vue'
import { MESSAGE_STATUS, label as enumLabel } from '@/constants/enums'

const props = defineProps({
  message: { type: Object, required: true },
  selfId: { type: [String, Number], default: '' },
  selfAvatar: { type: String, default: '' },
  selfName: { type: String, default: '我' },
  peerName: { type: String, default: '' }
})

defineEmits(['retry', 'open-link'])

const mine = computed(() => String(props.message.senderId) === String(props.selfId))
const recalled = computed(() => Number(props.message.status) === 3)
// 收款确认卡（cardType=4）不再画成气泡卡，改成一行居中提示
const receiptNotice = computed(
  () => Number(props.message.contentType) === 3 && Number(props.message.cardType) === 4
)
const receiptText = computed(() => {
  const who = mine.value
    ? '你'
    : props.message.senderNickname || props.peerName || '对方'
  return `${who}已收款`
})
// 撤回提示要说明是谁撤回的：自己撤回写"你"，对方撤回用对方昵称
const recallText = computed(() => {
  const who = mine.value
    ? '你'
    : props.message.senderNickname || props.peerName || '对方'
  return `${who}撤回了一条消息`
})
const avatarUrl = computed(() => (mine.value ? props.selfAvatar : props.message.senderAvatarUrl || ''))
const avatarName = computed(() =>
  mine.value ? props.selfName || '我' : props.message.senderNickname || '对方'
)
const statusText = computed(() => {
  if (props.message.localOnly) return '发送中'
  return enumLabel(MESSAGE_STATUS, Number(props.message.status), '')
})
const statusClass = computed(() => ({
  'bubble-status--fail': Number(props.message.status) === 2
}))
const timeText = computed(() => {
  const value = props.message.createdAt
  if (!value) return ''
  return String(value).replace('T', ' ').slice(11, 16)
})
</script>

<style scoped>
.bubble-row {
  display: flex;
  flex-direction: row;
  align-items: flex-start;
  gap: 8px;
  margin-bottom: 14px;
}

.bubble-row--mine {
  flex-direction: row-reverse;
}

.bubble-avatar {
  margin-top: 2px;
}

.bubble-main {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  max-width: 78%;
  min-width: 0;
}

.bubble-row--mine .bubble-main {
  align-items: flex-end;
}

.bubble {
  max-width: 100%;
  padding: 9px 12px;
  border-radius: 10px;
  background: #fff;
  line-height: 1.5;
  font-size: 14px;
  word-break: break-word;
  white-space: pre-line;
  box-shadow: 0 1px 2px rgba(0, 0, 0, 0.04);
}

.bubble-link {
  display: flex;
  align-items: center;
  gap: 2px;
  margin-top: 8px;
  padding: 7px 10px;
  border: none;
  border-radius: 8px;
  background: #fff7f0;
  color: #e8590c;
  font-size: 12px;
  font-family: inherit;
  cursor: pointer;
}

.bubble-row--mine .bubble {
  background: #ffe7d9;
}

.bubble--card {
  padding: 0;
  background: transparent;
  box-shadow: none;
}

.bubble-row--mine .bubble--card {
  background: transparent;
}

.bubble-system {
  margin: 4px 0 14px;
  text-align: center;
  color: #86909c;
  font-size: 12px;
  line-height: 1.5;
}

.bubble-meta {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 4px;
  color: #c9cdd4;
  font-size: 11px;
}

.bubble-status--fail {
  color: #f53f3f;
}

.bubble-retry {
  font-size: 14px;
}
</style>
