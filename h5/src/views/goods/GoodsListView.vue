<template>
  <div class="page">
    <van-nav-bar title="二手市场" fixed placeholder />

    <van-tabs v-model:active="category" @change="onCategoryChange">
      <van-tab v-for="c in categories" :key="c.value" :title="c.label" :name="c.value" />
    </van-tabs>

    <div v-if="list.length" class="feed-columns">
      <GoodsCard v-for="item in list" :key="item.goodsId" :item="item" @open="openDetail" />
    </div>

    <!-- 首屏骨架：避免 Mock/接口返回前出现空白页 -->
    <div v-if="loading && !list.length && !error" class="goods-skeleton">
      <van-skeleton v-for="n in 4" :key="n" title :row="2" class="goods-skeleton__item" />
    </div>

    <div v-if="error" class="load-error" @click="onRetry">加载失败，点击重试</div>

    <van-list
      v-model:loading="loading"
      :finished="finished"
      :finished-text="error ? '' : '没有更多了'"
      @load="load"
    />
    <van-empty v-if="!error && finished && list.length === 0" description="暂无闲置" />

    <van-button
      type="primary"
      round
      icon="plus"
      class="publish-fab"
      :loading="checking"
      @click="onPublish"
    >
      挂售
    </van-button>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { showDialog } from 'vant'
import GoodsCard from '@/components/GoodsCard.vue'
import { getGoodsList } from '@/api/modules/goods'
import { useCursorList } from '@/composables/useCursorList'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const userStore = useUserStore()
const checking = ref(false)

const categories = [
  { label: '全部', value: '' },
  { label: '书籍', value: '书籍' },
  { label: '数码', value: '数码' },
  { label: '衣物', value: '衣物' },
  { label: '其他', value: '其他' },
]
const category = ref('')

const { list, loading, finished, error, load, reset } = useCursorList(
  (cursor) => getGoodsList({ category: category.value || undefined, cursor, size: 10 }),
  10,
)

function onCategoryChange() {
  reset()
  load()
}

// 首屏显式拉一次，不依赖 van-list 的可见性探测
onMounted(load)

function onRetry() {
  reset()
  load()
}

function openDetail(id: string) {
  router.push(`/goods/${id}`)
}

async function onPublish() {
  // 挂售需 L3：先确保资料已就绪，再判断；未认证先引导，不硬报错
  checking.value = true
  try {
    await userStore.ensureProfile()
    if (!userStore.isL3()) {
      await showDialog({
        title: '需要 L3 学校认证',
        message: '挂售闲置需要完成学校认证（L3）。请前往「我的 - 认证中心」完成认证后再挂售。',
        confirmButtonText: '我知道了',
      }).catch(() => {})
      return
    }
    router.push('/goods/publish')
  } finally {
    checking.value = false
  }
}
</script>

<style scoped>
.publish-fab {
  position: fixed;
  right: 16px;
  bottom: 80px;
  box-shadow: 0 4px 12px rgba(255, 107, 53, 0.4);
}
/* 悬浮挂售按钮是 fixed，不留白会盖住列表最后一张卡片（测试端 P2-1 同类问题） */
.page {
  padding-bottom: 88px;
}
.goods-skeleton {
  padding: 10px 12px;
}
.goods-skeleton__item {
  margin-bottom: 10px;
  background: #fff;
  border-radius: 12px;
  padding: 12px;
}
</style>
