<template>
  <div class="page--no-tab">
    <van-nav-bar title="动态详情" left-arrow fixed placeholder @click-left="$router.back()">
      <template #right>
        <van-icon name="warning-o" size="18" @click="reportVisible = true" />
      </template>
    </van-nav-bar>

    <div v-if="post" class="post-wrap">
      <div class="post-card mida-card">
        <div class="post-card__head">
          <van-image v-if="post.authorAvatar" :src="post.authorAvatar" round width="36" height="36" />
          <div class="post-card__author" @click="$router.push(`/user/${post.authorId}`)">
            <div class="post-card__name">{{ post.authorName }}</div>
            <div class="post-card__time">
              {{ post.createdAt }}
              <van-tag v-if="post.auditStatus === 0" type="warning" plain class="post-card__audit">
                审核中
              </van-tag>
            </div>
          </div>
        </div>
        <div class="post-card__content">{{ post.content }}</div>
        <div class="post-card__imgs">
          <van-image
            v-for="(img, i) in post.images"
            :key="i"
            :src="img"
            fit="cover"
            radius="8"
            class="post-card__img"
          />
        </div>
        <div class="post-card__actions">
          <div class="post-card__action" @click="onLike">
            <van-icon :name="post.liked ? 'like' : 'like-o'" :color="post.liked ? '#ff6b35' : ''" />
            {{ post.likeCount }}
          </div>
          <div class="post-card__action" @click="onCollect">
            <van-icon :name="post.collected ? 'star' : 'star-o'" :color="post.collected ? '#ff6b35' : ''" />
            {{ post.collectCount }}
          </div>
        </div>
      </div>

      <div class="comment-head mida-section-title">评论</div>
      <div class="comment-list mida-card">
        <van-empty v-if="comments.length === 0" description="暂无评论" />
        <div v-for="c in comments" :key="c.commentId" class="comment-item">
          <div class="comment-item__name">{{ c.userName }}</div>
          <div class="comment-item__content">{{ c.content }}</div>
        </div>
      </div>
    </div>

    <div class="comment-bar">
      <van-field
        v-model="commentText"
        placeholder="说点什么…"
        @keyup.enter="onComment"
      />
      <van-button type="primary" size="small" :loading="submitting" @click="onComment">
        发送
      </van-button>
    </div>

    <!-- #59 举报 -->
    <van-action-sheet
      v-model:show="reportVisible"
      :actions="reportActions"
      cancel-text="取消"
      description="选择举报理由"
      @select="onReport"
    />
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { showToast, showSuccessToast } from 'vant'
import {
  getPostDetail,
  likePost,
  unlikePost,
  collectPost,
  addComment,
  submitReport,
} from '@/api/modules/content'
import { createIdempotency } from '@/utils/idempotency'
import type { FeedItem, CommentItem } from '@/api/types'
import { ApiError, toastError } from '@/utils/error'

const route = useRoute()
const postId = String(route.params.id)

const post = ref<FeedItem | null>(null)
const comments = ref<CommentItem[]>([])
const commentText = ref('')
const submitting = ref(false)

/** 评论幂等：失败重试沿用同一个 key */
const commentIdem = createIdempotency()

onMounted(async () => {
  try {
    const detail = await getPostDetail(postId)
    post.value = detail.post
    comments.value = detail.comments
  } catch (e) {
    toastError(e)
  }
})

async function onLike() {
  if (!post.value) return
  try {
    if (post.value.liked) {
      const res = await unlikePost(postId)
      post.value.liked = res.liked
      post.value.likeCount = res.likeCount
    } else {
      const res = await likePost(postId)
      post.value.liked = res.liked
      post.value.likeCount = res.likeCount
    }
  } catch (e) {
    toastError(e)
  }
}

async function onCollect() {
  if (!post.value) return
  try {
    const res = await collectPost(postId)
    post.value.collected = res.collected
    post.value.collectCount += res.collected ? 1 : -1
  } catch (e) {
    toastError(e)
  }
}

async function onComment() {
  const content = commentText.value.trim()
  if (!content) return
  if (!post.value) return
  submitting.value = true
  try {
    const res = await addComment(postId, { content }, commentIdem())
    commentIdem.reset()
    showSuccessToast(res.auditStatus === 0 ? '评论已提交，审核中' : '评论成功')
    commentText.value = ''
    const detail = await getPostDetail(postId)
    comments.value = detail.comments
  } catch (e) {
    if (e instanceof ApiError && e.code === 4001) {
      showToast('评论命中审核规则，请修改后重试')
    } else {
      toastError(e)
    }
  } finally {
    submitting.value = false
  }
}

/** 举报理由（reason 枚举待后端确认，暂按 1–5 顺序） */
const reportVisible = ref(false)
const reportActions = [
  { name: '垃圾广告', value: 1 },
  { name: '色情低俗', value: 2 },
  { name: '违法违规', value: 3 },
  { name: '人身攻击', value: 4 },
  { name: '其他', value: 5 },
]

async function onReport(action: { name: string; value?: number }) {
  reportVisible.value = false
  try {
    await submitReport({ targetType: 2, targetId: postId, reason: action.value ?? 5 })
    showSuccessToast('已提交举报，我们会尽快处理')
  } catch (e) {
    toastError(e)
  }
}
</script>

<style scoped>
.post-wrap {
  padding: 12px;
}
.post-card {
  padding: 12px;
}
.post-card__head {
  display: flex;
  align-items: center;
  gap: 8px;
}
.post-card__author {
  cursor: pointer;
}
.post-card__name {
  font-size: 14px;
  font-weight: 600;
}
.post-card__time {
  font-size: 12px;
  color: var(--mida-text-secondary);
  display: flex;
  align-items: center;
  gap: 6px;
}
.post-card__content {
  font-size: 15px;
  line-height: 1.6;
  margin: 10px 0;
  white-space: pre-wrap;
}
.post-card__imgs {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 6px;
}
.post-card__img {
  width: 100%;
  height: 100px;
}
.post-card__actions {
  display: flex;
  gap: 24px;
  margin-top: 12px;
  color: var(--mida-text-secondary);
}
.post-card__action {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  cursor: pointer;
}
.comment-list {
  padding: 12px;
  margin: 0 12px;
}
.comment-item {
  padding: 8px 0;
  border-bottom: 1px solid #f0f0f0;
}
.comment-item:last-child {
  border-bottom: none;
}
.comment-item__name {
  font-size: 13px;
  color: var(--mida-text-secondary);
}
.comment-item__content {
  font-size: 14px;
  margin-top: 4px;
}
.comment-bar {
  position: fixed;
  left: 0;
  right: 0;
  bottom: 0;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 12px;
  background: #fff;
  border-top: 1px solid #f0f0f0;
}
</style>
