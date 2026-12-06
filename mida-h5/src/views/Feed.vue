<template>
  <div class="page feed">
    <van-nav-bar title="搭子动态" left-arrow fixed placeholder @click-left="router.back()">
      <template #right>
        <span class="feed__publish-link" @click="goPublish">发动态</span>
      </template>
    </van-nav-bar>

    <div class="feed__head">
      <div>
        <h1>同城搭子在想什么</h1>
        <p>活动复盘、找搭子、随手记录，都在这里。</p>
      </div>
      <div class="feed__tabs">
        <button
          v-for="item in FEED_TYPES"
          :key="item.value"
          type="button"
          :class="{ 'is-active': type === item.value }"
          @click="switchType(item.value)"
        >
          {{ item.label }}
        </button>
      </div>
    </div>

    <div class="feed__list">
      <CursorList
        ref="listRef"
        :fetcher="fetchPage"
        row-key="postId"
        :columns="1"
        empty-text="这里还没有动态，发一条打个招呼"
      >
        <template #empty>
          <van-button size="small" type="primary" plain @click="goPublish">发第一条动态</van-button>
        </template>
        <template #item="{ item }">
          <PostCard
            :post="item"
            @open="openPost"
            @user="openUser"
            @like="toggleLike"
            @comment="openPost"
            @collect="toggleCollect"
          />
        </template>
      </CursorList>
    </div>

    <div class="feed__fab">
      <van-button type="primary" round icon="edit" @click="goPublish">发动态</van-button>
    </div>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { showToast } from 'vant'
import CursorList from '@/components/CursorList.vue'
import PostCard from '@/components/PostCard.vue'
import { listFeeds, likePost, unlikePost, collectPost, uncollectPost } from '@/api/social'
import { FEED_TYPES } from '@/constants/social'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const userStore = useUserStore()
const listRef = ref(null)
const type = ref('recommend')
const busyKey = ref('')

function fetchPage({ cursor, size }) {
  return listFeeds({ type: type.value, cursor, size })
}

function switchType(value) {
  if (type.value === value) return
  type.value = value
  listRef.value?.refresh()
}

function openPost(post) {
  router.push(`/post/${post.postId}`)
}

function openUser(userId) {
  if (!userId) return
  router.push(`/user/${userId}`)
}

function patchPost(postId, updater) {
  listRef.value?.patchItem((item) => String(item.postId) === String(postId), updater)
}

async function toggleLike(post) {
  if (busyKey.value) return
  busyKey.value = `like-${post.postId}`
  try {
    const result = post.liked ? await unlikePost(post.postId) : await likePost(post.postId)
    patchPost(post.postId, () => ({
      liked: Boolean(result?.liked ?? !post.liked),
      likeCount: Number(result?.likeCount ?? post.likeCount ?? 0)
    }))
  } catch (e) {
    showToast(e.message || '点赞失败')
  } finally {
    busyKey.value = ''
  }
}

async function toggleCollect(post) {
  if (busyKey.value) return
  busyKey.value = `collect-${post.postId}`
  try {
    const result = post.collected ? await uncollectPost(post.postId) : await collectPost(post.postId)
    patchPost(post.postId, () => ({
      collected: Boolean(result?.collected ?? !post.collected),
      collectCount: Math.max(0, Number(post.collectCount || 0) + (post.collected ? -1 : 1))
    }))
  } catch (e) {
    showToast(e.message || '收藏失败')
  } finally {
    busyKey.value = ''
  }
}

function goPublish() {
  if (Number(userStore.authLevel || 1) < 2) {
    showToast('发动态需要 L2 实名认证')
    router.push({ name: 'authCenter', query: { from: '/post/publish' } })
    return
  }
  router.push('/post/publish')
}
</script>

<style scoped>
.feed {
  background:
    radial-gradient(80% 30% at 100% 0%, rgba(255, 122, 69, 0.12), transparent 64%),
    linear-gradient(180deg, #fbfbfc 0%, #f6f7f9 40%, #f6f7f9 100%);
}

.feed__publish-link {
  padding: 5px 10px;
  border-radius: 999px;
  background: #fff1e9;
  color: var(--mida-primary-deep);
  font-size: 12px;
}

.feed__head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  padding: 16px 20px 4px;
}

.feed__head h1 {
  margin: 0;
  font-size: 19px;
  letter-spacing: 0.2px;
}

.feed__head p {
  margin: 4px 0 0;
  font-size: 12px;
  color: var(--mida-text-weak);
}

.feed__tabs {
  flex: none;
  display: flex;
  gap: 4px;
  padding: 3px;
  border-radius: 999px;
  background: #fff;
  border: 1px solid rgba(31, 35, 41, 0.05);
}

.feed__tabs button {
  padding: 6px 12px;
  border: none;
  border-radius: 999px;
  background: transparent;
  color: #626a75;
  font-size: 12px;
  font-family: inherit;
  cursor: pointer;
}

.feed__tabs button.is-active {
  background: linear-gradient(135deg, #ff8a5c, #f4511e);
  color: #fff;
  box-shadow: 0 4px 12px rgba(244, 81, 30, 0.24);
}

.feed__list {
  padding: 10px 20px 100px;
}

.feed__fab {
  position: fixed;
  right: max(20px, calc((100vw - var(--mida-shell-width)) / 2 + 20px));
  bottom: calc(24px + env(safe-area-inset-bottom));
  z-index: 18;
}

@media (min-width: 900px) {
  .feed__head,
  .feed__list {
    padding-left: 32px;
    padding-right: 32px;
  }

  /* 单列满宽一行文字会拉得过长，这里收到 880px 居中，读起来更像信息流 */
  .feed__head,
  .feed__list {
    max-width: 880px;
    margin-left: auto;
    margin-right: auto;
  }

  .feed__fab {
    right: max(32px, calc((100vw - var(--mida-shell-width)) / 2 + 32px));
  }
}

/* 桌面端顶部已有"发动态"入口，去掉悬浮按钮避免与侧栏发布重复 */
@media (min-width: 1024px) {
  .feed__fab {
    display: none;
  }
}

@media (max-width: 520px) {
  .feed__head {
    flex-direction: column;
    align-items: stretch;
  }

  .feed__tabs {
    align-self: flex-start;
  }

  .feed__head,
  .feed__list {
    padding-left: 14px;
    padding-right: 14px;
  }

  .feed__fab {
    right: 14px;
    bottom: calc(18px + env(safe-area-inset-bottom));
  }
}
</style>
