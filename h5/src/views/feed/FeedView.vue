<template>
  <div class="page">
    <van-nav-bar title="搭子动态" fixed placeholder>
      <template #right>
        <van-icon name="plus" size="20" @click="$router.push('/publish')" />
      </template>
    </van-nav-bar>

    <van-tabs v-model:active="type" shrink @change="onTypeChange">
      <van-tab title="推荐" name="recommend" />
      <van-tab title="关注" name="follow" />
      <van-tab title="同校" name="school" />
    </van-tabs>

    <van-pull-refresh v-model="refreshing" @refresh="onRefresh">
      <div v-if="list.length" class="feed-columns">
        <FeedCard v-for="item in list" :key="item.postId" :item="item" @open="openDetail" />
      </div>

      <!-- 首屏骨架：避免空屏等待 -->
      <div v-if="loading && !list.length" class="feed-skeleton">
        <van-skeleton v-for="n in 4" :key="n" title :row="3" class="feed-skeleton__item" />
      </div>

      <div v-if="error" class="load-error" @click="onRetry">加载失败，点击重试</div>
      <van-empty
        v-else-if="finished && !list.length"
        description="还没有动态，来发第一条吧"
      />
    </van-pull-refresh>

    <van-list
      v-model:loading="loading"
      :finished="finished"
      :finished-text="error ? '' : '没有更多了'"
      @load="load"
    />
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import FeedCard from '@/components/FeedCard.vue'
import { getFeeds } from '@/api/modules/content'
import { useCursorList } from '@/composables/useCursorList'

const router = useRouter()
const type = ref('recommend')
const refreshing = ref(false)

const { list, loading, finished, error, load, reset } = useCursorList(
  (cursor) => getFeeds({ type: type.value, cursor, size: 10 }),
  10,
)

// 首屏显式拉一次：van-list 的可见性探测会被骨架/长列表影响，不能只靠 @load
onMounted(load)

function onTypeChange() {
  reset()
  load()
}

/** 下拉刷新：重置游标后重新拉第一页 */
async function onRefresh() {
  reset()
  await load()
  refreshing.value = false
}

function onRetry() {
  reset()
  load()
}

function openDetail(postId: string) {
  router.push(`/post/${postId}`)
}
</script>

<style scoped>
.feed-skeleton {
  padding: 10px 12px;
}
.feed-skeleton__item {
  margin-bottom: 12px;
  background: #fff;
  border-radius: 12px;
  padding: 12px;
}
</style>
