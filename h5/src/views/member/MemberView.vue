<template>
  <div class="page">
    <van-nav-bar title="会员中心" fixed placeholder />

    <div class="member-hero">
      <div class="member-hero__title">
        {{ userStore.memberStatus() === 2 ? '会员已生效' : '开通会员，解锁更多权益' }}
      </div>
      <div class="member-hero__sub">发布次数、置顶曝光等增值权益</div>
    </div>

    <div class="mida-section-title">会员套餐</div>
    <div class="package-list">
      <div
        v-for="p in packages"
        :key="p.packageId"
        class="package-card mida-card"
        :class="{ 'package-card--active': selected?.packageId === p.packageId }"
        @click="selected = p"
      >
        <div class="package-card__name">{{ p.name }}</div>
        <div class="package-card__price">¥{{ p.price }}<span class="unit">/{{ p.durationMonth }}月</span></div>
        <div class="package-card__benefits">
          <div v-for="b in p.benefits" :key="b">· {{ b }}</div>
        </div>
      </div>
    </div>

    <van-button type="primary" block round :loading="ordering" class="buy-btn" @click="onBuy">
      立即开通
    </van-button>

    <div class="mida-section-title">增值服务（简版）</div>
    <div class="value-add mida-card">
      <div class="value-add__row">
        <div>
          <div class="value-add__name">置顶券</div>
          <div class="value-add__desc">动态/闲置置顶曝光</div>
        </div>
        <van-button size="small" type="warning" plain round @click="onTopup">购买</van-button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { showToast, showSuccessToast } from 'vant'
import { getMemberPackages, createMemberOrder, createValueAddedOrder, getOrderStatus } from '@/api/modules/member'
import { Bridge } from '@/bridge'
import { useUserStore } from '@/stores/user'
import { createIdempotency } from '@/utils/idempotency'
import type { MemberPackage } from '@/api/types'
import { toastError } from '@/utils/error'

const userStore = useUserStore()
const packages = ref<MemberPackage[]>([])
const selected = ref<MemberPackage | null>(null)
const ordering = ref(false)

/** 两笔钱各持一个幂等键：连点不重复下单；支付成功后重置，允许再次购买 */
const memberIdem = createIdempotency()
const topupIdem = createIdempotency()

onMounted(async () => {
  try {
    await userStore.loadProfile()
    const res = await getMemberPackages()
    packages.value = res.list
    if (res.list.length) selected.value = res.list[0]
  } catch (e) {
    toastError(e)
  }
})

async function onBuy() {
  if (!selected.value) return showToast('请选择套餐')
  ordering.value = true
  try {
    const order = await createMemberOrder(
      {
        packageId: selected.value.packageId,
        durationMonth: selected.value.durationMonth,
      },
      memberIdem(),
    )
    // Mock 收银台（替身，账务逻辑后端全真）
    const pay = await Bridge.openCashier(order.orderNo)
    if (pay.code !== 0) return showToast(pay.message || '支付失败')
    showToast('请在收银台完成支付')
    if (await pollOrder(order.orderNo)) memberIdem.reset()
  } catch (e) {
    toastError(e)
  } finally {
    ordering.value = false
  }
}

async function onTopup() {
  ordering.value = true
  try {
    const order = await createValueAddedOrder({ type: 1 }, topupIdem())
    const pay = await Bridge.openCashier(order.orderNo)
    if (pay.code !== 0) return showToast(pay.message || '支付失败')
    showToast('请在收银台完成支付')
    if (await pollOrder(order.orderNo)) topupIdem.reset()
  } catch (e) {
    toastError(e)
  } finally {
    ordering.value = false
  }
}

/** 主动补单（#47）：轮询 3 次，返回是否已支付成功 */
async function pollOrder(orderNo: string): Promise<boolean> {
  for (let i = 0; i < 3; i++) {
    await new Promise((r) => setTimeout(r, 1000))
    const res = await getOrderStatus(orderNo)
    if (res.status === 2) {
      showSuccessToast('支付成功，权益已生效')
      await userStore.loadProfile(true)
      return true
    }
  }
  showToast('支付结果确认中，可在订单中查看')
  return false
}
</script>

<style scoped>
.member-hero {
  margin: 12px;
  padding: 20px;
  border-radius: 12px;
  background: linear-gradient(135deg, #ff6b35, #ffb199);
  color: #fff;
}
.member-hero__title {
  font-size: 18px;
  font-weight: 700;
}
.member-hero__sub {
  margin-top: 6px;
  font-size: 13px;
  opacity: 0.9;
}
.package-list {
  padding: 0 12px;
}
.package-card {
  padding: 14px;
  margin-bottom: 10px;
  cursor: pointer;
  border: 1px solid transparent;
}
.package-card--active {
  border-color: var(--mida-primary);
}
.package-card__name {
  font-size: 15px;
  font-weight: 600;
}
.package-card__price {
  color: var(--mida-primary);
  font-size: 22px;
  font-weight: 700;
  margin: 6px 0;
}
.package-card__price .unit {
  font-size: 12px;
  color: var(--mida-text-secondary);
  font-weight: 400;
}
.package-card__benefits {
  font-size: 13px;
  color: var(--mida-text-secondary);
  line-height: 1.7;
}
.buy-btn {
  margin: 12px;
  width: calc(100% - 24px);
}
.value-add {
  margin: 0 12px;
  padding: 14px;
}
.value-add__row {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.value-add__name {
  font-weight: 600;
}
.value-add__desc {
  font-size: 12px;
  color: var(--mida-text-secondary);
  margin-top: 4px;
}
</style>
