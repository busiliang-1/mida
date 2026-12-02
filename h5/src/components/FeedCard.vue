<template>
  <div class="feed-card mida-card" @click="$emit('open', item.postId)">
    <van-image
      v-if="cover"
      :src="cover"
      fit="cover"
      radius="8 8 0 0"
      class="feed-card__cover"
      lazy-load
    />
    <div class="feed-card__body">
      <div class="feed-card__content">{{ item.content }}</div>
      <div class="feed-card__meta">
        <span class="feed-card__author">
          <van-image v-if="item.authorAvatar" :src="item.authorAvatar" round width="18" height="18" />
          <span v-else class="feed-card__avatar">{{ (item.authorName || '用').slice(0, 1) }}</span>
          <span class="feed-card__author-name">{{ item.authorName }}</span>
        </span>
        <span class="feed-card__stats">
          <span><van-icon name="like-o" /> {{ item.likeCount }}</span>
          <span><van-icon name="comment-o" /> {{ item.commentCount }}</span>
        </span>
      </div>
      <div v-if="timeText" class="feed-card__time">{{ timeText }}</div>
      <!-- 先审后发：待审内容只有作者本人能看到（后端保证），这里给出状态提示 -->
      <div v-if="item.auditStatus === 0" class="feed-card__audit">
        <van-tag type="warning" plain>审核中</van-tag>
        <span class="feed-card__audit-tip">仅自己可见，通过后公开</span>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { FeedItem } from '@/api/types'

const props = defineProps<{ item: FeedItem }>()
defineEmits<{ open: [postId: string] }>()

const cover = computed(() => props.item.images?.[0])
const timeText = computed(() => {
  const s = props.item.createdAt || ''
  return s.length >= 16 ? `${s.slice(5, 10)} ${s.slice(11, 16)}` : ''
})
</script>

<style scoped>
.feed-card {
  overflow: hidden;
  cursor: pointer;
}
.feed-card__cover {
  width: 100%;
  max-height: 220px;
  display: block;
}
.feed-card__body {
  padding: 10px 10px 10px;
}
.feed-card__content {
  font-size: 14px;
  line-height: 1.5;
  color: var(--mida-text);
  display: -webkit-box;
  -webkit-line-clamp: 3;
  -webkit-box-orient: vertical;
  overflow: hidden;
  margin-bottom: 10px;
}
.feed-card__meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  font-size: 12px;
  color: var(--mida-text-secondary);
}
.feed-card__author {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  min-width: 0;
}
.feed-card__avatar {
  width: 18px;
  height: 18px;
  border-radius: 50%;
  background: var(--mida-primary-light);
  color: var(--mida-primary);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 11px;
  font-weight: 600;
  flex-shrink: 0;
}
.feed-card__author-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.feed-card__stats {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}
.feed-card__stats span {
  display: inline-flex;
  align-items: center;
  gap: 2px;
}
.feed-card__time {
  margin-top: 6px;
  font-size: 11px;
  color: #b0b0b0;
}
.feed-card__audit {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 8px;
}
.feed-card__audit-tip {
  font-size: 11px;
  color: var(--mida-text-secondary);
}
</style>
