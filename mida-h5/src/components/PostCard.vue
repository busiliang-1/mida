<template>
  <article class="post-card" @click="$emit('open', post)">
    <header v-if="showAuthor" class="post-card__head">
      <UserAvatar
        :src="post.avatarUrl || ''"
        :name="post.nickname || '搭子'"
        :size="38"
        @click.stop="$emit('user', post.userId)"
      />
      <div class="post-card__who" @click.stop="$emit('user', post.userId)">
        <strong>{{ post.nickname || `用户 ${post.userId}` }}</strong>
        <span>{{ formatPostTime(post.createTime || post.createdAt) }}</span>
      </div>
      <van-tag v-if="auditTag" plain type="warning" class="post-card__audit">{{ auditTag }}</van-tag>
    </header>

    <div class="post-card__body">
      <p class="post-card__content">{{ post.content }}</p>
      <div v-if="images.length" class="post-card__images" :class="`post-card__images--${Math.min(images.length, 3)}`">
        <van-image
          v-for="(image, index) in images"
          :key="`${post.postId}-${index}`"
          :src="image"
          fit="cover"
          class="post-card__image"
          @click.stop="preview(index)"
        />
      </div>
    </div>

    <footer v-if="actions" class="post-card__foot">
      <button type="button" :class="{ 'is-on': post.liked }" @click.stop="$emit('like', post)">
        <van-icon :name="post.liked ? 'like' : 'like-o'" />
        {{ post.likeCount || 0 }}
      </button>
      <button type="button" @click.stop="$emit('comment', post)">
        <van-icon name="chat-o" />
        {{ post.commentCount || 0 }}
      </button>
      <button type="button" :class="{ 'is-on': post.collected }" @click.stop="$emit('collect', post)">
        <van-icon :name="post.collected ? 'star' : 'star-o'" />
        {{ post.collectCount || 0 }}
      </button>
    </footer>
  </article>
</template>

<script setup>
import { computed } from 'vue'
import { showImagePreview } from 'vant'
import UserAvatar from './UserAvatar.vue'
import { formatPostTime, postAuditText } from '@/constants/social'

const props = defineProps({
  post: { type: Object, required: true },
  showAuthor: { type: Boolean, default: true },
  actions: { type: Boolean, default: true }
})

defineEmits(['open', 'user', 'like', 'comment', 'collect'])

const images = computed(() =>
  Array.isArray(props.post.images) ? props.post.images.filter(Boolean).slice(0, 3) : []
)

const auditTag = computed(() => {
  const status = Number(props.post.auditStatus)
  if (!Number.isFinite(status) || status === 1) return ''
  return postAuditText(status)
})

function preview(index) {
  showImagePreview({ images: images.value, startPosition: index })
}
</script>

<style scoped>
.post-card {
  display: flex;
  flex-direction: column;
  height: 100%;
  padding: 14px 15px 12px;
  border-radius: 16px;
  background: #fff;
  border: 1px solid rgba(31, 35, 41, 0.04);
  box-shadow: 0 6px 20px rgba(31, 35, 41, 0.05);
  cursor: pointer;
}

.post-card__head {
  display: flex;
  align-items: center;
  gap: 9px;
}

.post-card__who {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.post-card__who strong {
  font-size: 13px;
  font-weight: 600;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.post-card__who span {
  font-size: 11px;
  color: var(--mida-text-weak);
}

.post-card__audit {
  flex: none;
}

.post-card__body {
  flex: 1;
  padding-top: 10px;
}

.post-card__content {
  margin: 0;
  font-size: 14px;
  line-height: 1.62;
  color: #303540;
  white-space: pre-wrap;
  word-break: break-word;
  display: -webkit-box;
  -webkit-line-clamp: 6;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.post-card__images {
  display: grid;
  gap: 4px;
  margin-top: 9px;
  border-radius: 10px;
  overflow: hidden;
}

.post-card__images--1 {
  grid-template-columns: minmax(0, 1fr);
}

.post-card__images--2 {
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.post-card__images--3 {
  grid-template-columns: repeat(3, minmax(0, 1fr));
}

.post-card__image {
  width: 100%;
  aspect-ratio: 1 / 1;
  background: #f2f3f5;
}

/* 宽屏单图不再按 1:1 撑满，横版 16:10 且最高 420px，单列铺满时也不会一张图占满屏 */
@media (min-width: 900px) {
  .post-card__images--1 .post-card__image {
    aspect-ratio: 16 / 10;
    max-height: 420px;
    overflow: hidden;
  }
}

.post-card__foot {
  display: flex;
  align-items: center;
  gap: 18px;
  margin-top: 10px;
  padding-top: 9px;
  border-top: 1px solid #f1f2f4;
}

.post-card__foot button {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 0;
  border: none;
  background: transparent;
  color: #86909c;
  font-size: 12px;
  font-family: inherit;
  cursor: pointer;
}

.post-card__foot button .van-icon {
  font-size: 16px;
}

.post-card__foot button.is-on {
  color: var(--mida-primary-deep);
}
</style>
