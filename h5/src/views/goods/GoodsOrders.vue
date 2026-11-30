<template>
  <div class="page">
    <van-nav-bar title="我的二手订单" left-arrow fixed placeholder @click-left="$router.back()" />

    <van-tabs v-model:active="role" @change="onRoleChange">
      <van-tab title="买到的" :name="1" />
      <van-tab title="卖出的" :name="2" />
    </van-tabs>

    <div class="order-list">
      <div v-for="o in list" :key="o.orderId" class="order-card mida-card" @click="openGoods(o.goodsId)">
        <van-image :src="o.cover" fit="cover" class="order-card__cover" />
        <div class="order-card__body">
          <div class="order-card__title">{{ o.goodsTitle }}</div>
          <div class="order-card__price">¥{{ o.price }}</div>
          <div class="order-card__meta">
            <van-tag plain>{{ statusText(o.status) }}</van-tag>
            <van-button
              v-if="role === 1 && o.status === 0"
              size="mini"
              type="primary"
              @click.stop="onConfirm(o)"
            >
              确认完成
            </van-button>
          </div>
        </div>
      </div>
    </div>

    <van-list
      v-model:loading="loading"
      :finished="finished"
      :finished-text="error ? '' : '没有更多了'"
      @load="load"
    />
    <div v-if="error" class="load-error" @click="onRetry">加载失败，点击重试</div>
    <van-empty v-if="!error && finished && list.length === 0" description="暂无订单" />
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { showConfirmDialog, showSuccessToast } from 'vant'
import { getGoodsOrders, confirmGoodsOrder } from '@/api/modules/goods'
import { useCursorList } from '@/composables/useCursorList'
import type { GoodsOrder } from '@/api/types'
import { toastError } from '@/utils/error'

const router = useRouter()
const role = ref<1 | 2>(1)

const { list, loading, finished, error, load, reset } = useCursorList(
  (cursor) => getGoodsOrders({ role: role.value, cursor }),
  10,
)

function statusText(status: number): string {
  const m: Record<number, string> = { 0: '待确认', 1: '已完成', 2: '已取消' }
  return m[status] ?? '待确认'
}

function onRoleChange() {
  reset()
  load()
}

// 首屏显式拉一次，不依赖 van-list 的可见性探测
onMounted(load)

function onRetry() {
  reset()
  load()
}

function openGoods(id: string) {
  router.push(`/goods/${id}`)
}

async function onConfirm(o: GoodsOrder) {
  try {
    await showConfirmDialog({ title: '确认已线下完成交易？' })
  } catch {
    return // 用户取消
  }
  try {
    await confirmGoodsOrder(o.orderId)
    showSuccessToast('已确认完成')
    reset()
    load()
  } catch (e) {
    toastError(e)
  }
}
</script>

<style scoped>
.order-list {
  padding: 12px;
}
.order-card {
  display: flex;
  gap: 10px;
  padding: 10px;
  margin-bottom: 10px;
}
.order-card__cover {
  width: 80px;
  height: 80px;
  border-radius: 8px;
  flex-shrink: 0;
}
.order-card__body {
  flex: 1;
  min-width: 0;
}
.order-card__title {
  font-size: 14px;
  font-weight: 600;
}
.order-card__price {
  color: var(--mida-primary);
  margin: 6px 0;
}
.order-card__meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
</style>
