<template>
  <div class="bubble-row" :class="{ 'bubble-row--mine': mine }">
    <div class="bubble" :class="{ 'bubble--system': recalled }">
      <template v-if="recalled">该消息已撤回</template>
      <template v-else-if="Number(message.contentType) === 3">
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
</template>

<script setup>
import { computed } from 'vue'
import ChatCard from './ChatCard.vue'
import { MESSAGE_STATUS, label as enumLabel } from '@/constants/enums'

const props = defineProps({
  message: { type: Object, required: true },
  selfId: { type: [String, Number], default: '' }
})

defineEmits(['retry', 'open-link'])

const mine = computed(() => String(props.message.senderId) === String(props.selfId))
const recalled = computed(() => Number(props.message.status) === 3)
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
  flex-direction: column;
  align-items: flex-start;
  margin-bottom: 14px;
}

.bubble-row--mine {
  align-items: flex-end;
}

.bubble {
  max-width: 78%;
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

.bubble--system {
  background: transparent;
  box-shadow: none;
  color: #86909c;
  font-size: 12px;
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
