<template>
  <div class="feed-card mida-card" @click="$emit('open', item.postId)">
    <van-image
      v-if="cover"
      :src="cover"
      fit="cover"
      radius="8"
      class="feed-card__cover"
      lazy-load
    />
    <div class="feed-card__body">
      <div class="feed-card__content">{{ item.content }}</div>
      <div class="feed-card__meta">
        <span class="feed-card__author">
          <van-image v-if="item.authorAvatar" :src="item.authorAvatar" round width="16" height="16" />
          {{ item.authorName }}
        </span>
        <span class="feed-card__likes">
          <van-icon name="like-o" /> {{ item.likeCount }}
        </span>
      </div>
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
  padding: 8px 10px 10px;
}
.feed-card__content {
  font-size: 14px;
  line-height: 1.5;
  color: var(--mida-text);
  display: -webkit-box;
  -webkit-line-clamp: 3;
  -webkit-box-orient: vertical;
  overflow: hidden;
  margin-bottom: 8px;
}
.feed-card__meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 12px;
  color: var(--mida-text-secondary);
}
.feed-card__author {
  display: inline-flex;
  align-items: center;
  gap: 4px;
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
