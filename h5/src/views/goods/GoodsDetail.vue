<template>
  <div class="page--no-tab" v-if="detail">
    <van-nav-bar title="商品详情" left-arrow fixed placeholder @click-left="$router.back()">
      <template #right>
        <van-icon name="warning-o" size="18" @click="reportVisible = true" />
      </template>
    </van-nav-bar>

    <van-swipe v-if="images.length" :autoplay="3000" class="goods-swipe">
      <van-swipe-item v-for="(img, i) in images" :key="i">
        <van-image :src="img" fit="cover" class="goods-swipe__img" />
      </van-swipe-item>
    </van-swipe>
    <div v-else class="goods-placeholder">
      <van-icon name="photo-o" size="44" />
      <span>卖家暂未上传实拍图</span>
    </div>

    <div class="detail-body">
      <div class="price-row">
        <span class="price">¥{{ detail.goods.price }}</span>
        <van-tag :type="statusType" plain>{{ statusText }}</van-tag>
      </div>
      <div class="title">{{ detail.goods.title }}</div>
      <div class="desc">{{ detail.goods.description || '卖家很懒，什么都没写' }}</div>

      <div class="mida-section-title">卖家信息</div>
      <div class="seller mida-card">
        <div class="seller__name">
          {{ detail.seller.nickname }}
          <van-tag v-if="detail.seller.authLevel >= 3" type="primary" plain>L3</van-tag>
        </div>
        <div class="seller__school">{{ detail.seller.schoolName || '同校' }}</div>
      </div>
    </div>

    <div class="bottom-bar">
      <van-button
        v-if="isSeller"
        type="danger"
        plain
        round
        @click="onOff"
      >
        下架
      </van-button>
      <van-button
        v-else
        type="primary"
        block
        round
        :disabled="detail.goods.status !== 0"
        :loading="ordering"
        @click="onOrder"
      >
        {{ detail.goods.status === 0 ? '立即下单' : '不可下单' }}
      </van-button>
    </div>

    <!-- #59 举报（targetType=5 二手） -->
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
import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showConfirmDialog, showSuccessToast, showToast } from 'vant'
import { getGoodsDetail, offGoods, createGoodsOrder } from '@/api/modules/goods'
import { submitReport } from '@/api/modules/content'
import { useUserStore } from '@/stores/user'
import { createIdempotency } from '@/utils/idempotency'
import type { GoodsDetail as GoodsDetailType } from '@/api/types'
import { ApiError, toastError } from '@/utils/error'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const goodsId = String(route.params.id)

const detail = ref<GoodsDetailType | null>(null)
const ordering = ref(false)

/** 一次下单一个幂等键：重复点击/重试不会生成两笔订单 */
const orderIdem = createIdempotency()

const images = computed(() => (detail.value?.goods.cover ? [detail.value.goods.cover] : []))
const isSeller = computed(() => {
  if (!detail.value) return false
  return userStore.profile?.userId === detail.value.goods.sellerId
})

const statusText = computed(() => {
  const m: Record<number, string> = { 0: '在售', 1: '已锁定', 2: '已完成', 3: '已下架' }
  return m[detail.value?.goods.status ?? 0] ?? '在售'
})
const statusType = computed(() => (detail.value?.goods.status === 0 ? 'primary' : 'default'))

onMounted(async () => {
  try {
    await userStore.ensureProfile()
    detail.value = await getGoodsDetail(goodsId)
  } catch (e) {
    toastError(e)
  }
})

async function onOff() {
  try {
    await showConfirmDialog({ title: '确认下架？', message: '下架后他人将无法看到该商品' })
  } catch {
    return // 用户取消
  }
  try {
    await offGoods(goodsId)
    showSuccessToast('已下架')
    detail.value!.goods.status = 3
  } catch (e) {
    toastError(e)
  }
}

async function onOrder() {
  // 下单需 L2：先本地拦一次，省一次失败往返（后端仍会校验）
  if (!userStore.isL2()) {
    showToast('购买需完成实名认证（L2）')
    return
  }
  ordering.value = true
  try {
    const res = await createGoodsOrder(goodsId, orderIdem())
    orderIdem.reset()
    showSuccessToast('下单成功，订单号 ' + res.orderNo)
    router.push('/goods/orders')
  } catch (e) {
    if (e instanceof ApiError && e.code === 1004) {
      showToast('不能购买自己的商品')
    } else if (e instanceof ApiError && e.isAuthInsufficient) {
      showToast('购买需完成实名认证（L2）')
    } else {
      toastError(e)
    }
  } finally {
    ordering.value = false
  }
}

/** 举报理由（reason 枚举待后端确认，暂按 1–5 顺序） */
const reportVisible = ref(false)
const reportActions = [
  { name: '垃圾广告', value: 1 },
  { name: '违禁物品', value: 2 },
  { name: '虚假信息', value: 3 },
  { name: '人身攻击', value: 4 },
  { name: '其他', value: 5 },
]

async function onReport(action: { name: string; value?: number }) {
  reportVisible.value = false
  try {
    await submitReport({ targetType: 5, targetId: goodsId, reason: action.value ?? 5 })
    showSuccessToast('已提交举报，我们会尽快处理')
  } catch (e) {
    toastError(e)
  }
}
</script>

<style scoped>
.goods-swipe {
  height: 300px;
}
.goods-swipe__img {
  width: 100%;
  height: 300px;
}
.goods-placeholder {
  height: 300px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  background: linear-gradient(135deg, #fff1e8, #ffe0cd);
  color: var(--mida-primary);
  font-size: 13px;
}
.detail-body {
  padding: 12px;
}
.price-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.price {
  color: var(--mida-primary);
  font-size: 26px;
  font-weight: 700;
}
.title {
  font-size: 16px;
  font-weight: 600;
  margin: 8px 0;
}
.desc {
  font-size: 14px;
  color: var(--mida-text-secondary);
  line-height: 1.6;
  white-space: pre-wrap;
}
.seller {
  padding: 12px;
  margin: 0 12px;
}
.seller__name {
  display: flex;
  align-items: center;
  gap: 6px;
  font-weight: 600;
}
.seller__school {
  font-size: 13px;
  color: var(--mida-text-secondary);
  margin-top: 4px;
}
.bottom-bar {
  position: fixed;
  left: 0;
  right: 0;
  bottom: 0;
  display: flex;
  gap: 12px;
  padding: 10px 16px;
  background: #fff;
  border-top: 1px solid #f0f0f0;
}
</style>
