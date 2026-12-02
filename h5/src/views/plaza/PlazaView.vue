<template>
  <div class="page">
    <van-nav-bar title="觅搭广场" fixed placeholder />

    <div class="plaza-hero">
      <div class="plaza-hero__title">找到搭子，淘到好物</div>
      <div class="plaza-hero__sub">校园搭子 · 同城闲置</div>
    </div>

    <div class="plaza-entries">
      <div class="entry-card entry-card--social" @click="router.push('/social')">
        <van-icon name="friends-o" size="26" />
        <div class="entry-card__text">
          <strong>交友中心</strong>
          <span>找搭子 · 附近的人</span>
        </div>
        <van-icon name="arrow" class="entry-card__arrow" />
      </div>
      <div class="entry-card entry-card--market" @click="router.push('/market')">
        <van-icon name="shop-o" size="26" />
        <div class="entry-card__text">
          <strong>二手集市</strong>
          <span>逛闲置 · 挂售好物</span>
        </div>
        <van-icon name="arrow" class="entry-card__arrow" />
      </div>
    </div>

    <div class="mida-section-title">搭子动态</div>
    <div v-if="list.length" class="feed-columns">
      <FeedCard v-for="item in list" :key="item.postId" :item="item" @open="openDetail" />
    </div>

    <div v-if="loading && !list.length && !error" class="plaza-skeleton">
      <van-skeleton v-for="n in 2" :key="n" title :row="3" class="plaza-skeleton__item" />
    </div>
    <div v-if="error" class="load-error" @click="onRetry">加载失败，点击重试</div>
    <van-empty v-else-if="finished && !list.length" description="还没有动态，来发第一条吧" />
  </div>
</template>

<script setup lang="ts">
import { onMounted } from 'vue'
import { useRouter } from 'vue-router'
import FeedCard from '@/components/FeedCard.vue'
import { getFeeds } from '@/api/modules/content'
import { useCursorList } from '@/composables/useCursorList'

const router = useRouter()

const { list, loading, finished, error, load, reset } = useCursorList(
  (cursor) => getFeeds({ type: 'recommend', cursor, size: 10 }),
  10,
)

onMounted(load)

function openDetail(postId: string) {
  router.push(`/post/${postId}`)
}

function onRetry() {
  reset()
  load()
}
</script>

<style scoped>
.plaza-hero {
  margin: 12px;
  padding: 20px;
  border-radius: 14px;
  background: linear-gradient(135deg, #ff9a6c, #f4511e);
  color: #fff;
}
.plaza-hero__title {
  font-size: 19px;
  font-weight: 700;
}
.plaza-hero__sub {
  margin-top: 6px;
  font-size: 12px;
  opacity: 0.9;
}
.plaza-entries {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
  padding: 0 12px;
}
.entry-card {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  padding: 14px 10px;
  border-radius: 12px;
  background: #fff;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.04);
  cursor: pointer;
}
.entry-card--social {
  color: #ff7a45;
}
.entry-card--market {
  color: #2f7de1;
}
.entry-card__text {
  min-width: 0;
  display: flex;
  flex-direction: column;
  line-height: 1.35;
}
.entry-card__text strong {
  color: var(--mida-text);
  font-size: 14px;
}
.entry-card__text span {
  color: var(--mida-text-secondary);
  font-size: 11px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.entry-card__arrow {
  margin-left: auto;
  color: #c8c9cc;
  flex-shrink: 0;
}
.plaza-skeleton {
  padding: 10px 12px;
}
.plaza-skeleton__item {
  margin-bottom: 10px;
  background: #fff;
  border-radius: 12px;
  padding: 12px;
}
</style>
