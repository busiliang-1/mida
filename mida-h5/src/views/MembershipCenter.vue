<template>
  <div class="page membership">
    <van-nav-bar title="会员中心" left-arrow fixed placeholder @click-left="router.back()" />

    <StateView :loading="loading" :error="error" :empty="false" @retry="load">
      <div class="section">
        <div class="member-hero" :class="{ 'member-hero--active': isActive }">
          <div class="member-hero__top">
            <div>
              <div class="member-hero__eyebrow">MIDA PLUS</div>
              <div class="member-hero__title">觅搭会员</div>
            </div>
            <span class="member-hero__badge">{{ isActive ? `${membership.planName || '会员'}生效中` : '未开通' }}</span>
          </div>
          <p v-if="isActive" class="member-hero__desc">
            有效期至 {{ formatDate(membership.expireAt) }}，还剩 {{ daysLeft }} 天
          </p>
          <p v-else class="member-hero__desc">
            开通会员，需求优先被看到，搭子推荐更多，转账额度更高。
          </p>
          <div class="member-hero__stats">
            <div>
              <strong>{{ isActive ? daysLeft : 0 }}</strong>
              <span>剩余天数</span>
            </div>
            <div>
              <strong>¥{{ totalSaved }}</strong>
              <span>累计省下</span>
            </div>
            <div>
              <strong>{{ orders.length }}</strong>
              <span>开通次数</span>
            </div>
          </div>
        </div>
      </div>

      <div class="section">
        <div class="card">
          <div class="card__title">会员权益</div>
          <div class="benefit-grid">
            <div v-for="item in benefits" :key="item.title" class="benefit-item">
              <div class="benefit-item__icon">
                <van-icon :name="item.icon" />
              </div>
              <div class="benefit-item__text">
                <strong>{{ item.title }}</strong>
                <span>{{ item.desc }}</span>
              </div>
            </div>
          </div>
        </div>
      </div>

      <div class="section">
        <div class="card">
          <div class="card__title">选择套餐</div>
          <div class="plan-list">
            <div
              v-for="plan in plans"
              :key="plan.planId"
              class="plan-card"
              :class="{ 'plan-card--active': selectedPlanId === plan.planId }"
              @click="selectedPlanId = plan.planId"
            >
              <span v-if="plan.tag" class="plan-card__tag">{{ plan.tag }}</span>
              <div class="plan-card__name">{{ plan.name }}</div>
              <div class="plan-card__price"><small>¥</small>{{ plan.price }}</div>
              <div class="muted plan-card__origin">原价 ¥{{ plan.originalPrice }}</div>
              <div class="plan-card__unit">{{ plan.unit }}</div>
              <van-icon v-if="selectedPlanId === plan.planId" name="success" class="plan-card__check" />
            </div>
          </div>

          <div class="member-pay">
            <div class="member-pay__row">
              <span>钱包余额</span>
              <span class="amount">¥{{ walletBalance }}</span>
            </div>
            <van-checkbox v-model="agree" shape="square" icon-size="16px">
              已阅读并同意《会员服务协议》
            </van-checkbox>
          </div>

          <van-button
            block
            round
            class="member-submit"
            :loading="submitting"
            @click="onSubscribe"
          >
            {{ isActive ? '立即续费' : '立即开通' }} · ¥{{ selectedPlan.price }}
          </van-button>
          <p class="muted member-pay__tip">
            套餐价格来自后端 member-packages；演示环境暂未接通支付回调，下单后不会自动扣款。
          </p>
        </div>
      </div>
    </StateView>

    <div class="section">
      <div class="card">
        <div class="card__title">开通记录</div>
        <StateView
          :loading="ordersLoading"
          :error="ordersError"
          :empty="orders.length === 0"
          empty-text="还没有开通记录"
          @retry="loadOrders"
        >
          <div v-for="order in orders" :key="order.orderNo" class="member-order">
            <div class="member-order__main">
              <strong>{{ order.planName }}</strong>
              <span class="muted">{{ order.createdAt }} · {{ order.payMethod }}</span>
            </div>
            <div class="member-order__amount amount">¥{{ order.amount }}</div>
          </div>
        </StateView>
      </div>
    </div>

    <div class="section">
      <div class="card member-notes">
        <div class="card__title">会员说明</div>
        <ul class="muted">
          <li>会员是虚拟服务，开通后不支持退款，到期前可继续续费。</li>
          <li>权益从开通成功后立即生效，到期未续费会自动恢复普通用户。</li>
          <li>当前为演示环境，会员套餐读取后端，支付回调尚未接通，下单不会自动扣款。</li>
        </ul>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showConfirmDialog, showSuccessToast, showToast } from 'vant'
import StateView from '@/components/StateView.vue'
import { createMembershipOrder, getMembership, listMembershipOrders } from '@/api/membership'
import { getWallet } from '@/api/trade'
import { HYBRID_MODE } from '@/api/hybrid'
import {
  MEMBER_BENEFITS,
  MEMBER_PLANS,
  daysBetween,
  parseDateTime
} from '@/constants/membership'

const router = useRouter()

const membership = ref({ status: 0, planId: '', planName: '', expireAt: '', totalSaved: '0.00', packages: [] })
const benefits = MEMBER_BENEFITS
const wallet = ref(null)
const orders = ref([])
const selectedPlanId = ref('quarterly')
const agree = ref(false)
const loading = ref(false)
const error = ref(null)
const submitting = ref(false)
const ordersLoading = ref(false)
const ordersError = ref(null)

const daysLeft = computed(() => {
  if (Number(membership.value.status) !== 1) return 0
  return daysBetween(new Date(), membership.value.expireAt)
})
const isActive = computed(() => daysLeft.value > 0)

// 套餐以后端 member-packages 为准；拿不到时退回前端默认套餐，保证页面不空白。
const plans = computed(() => {
  const packages = membership.value?.packages
  if (!Array.isArray(packages) || packages.length === 0) return MEMBER_PLANS
  const maxMonths = Math.max(...packages.map((item) => Number(item.months || 0)))
  return packages.map((item) => {
    const months = Number(item.months || 1)
    const price = Number(item.price || 0)
    return {
      planId: String(item.packageId),
      name: item.name || `${months} 个月会员`,
      days: months * 30,
      price: price.toFixed(2),
      originalPrice: (price * 1.25).toFixed(2),
      unit: `约 ¥${(price / (months * 30)).toFixed(2)}/天`,
      tag: months === maxMonths ? '最划算' : ''
    }
  })
})
const selectedPlan = computed(
  () => plans.value.find((plan) => plan.planId === selectedPlanId.value) || plans.value[0]
)
const totalSaved = computed(() => Number(membership.value.totalSaved || 0).toFixed(2))
const walletBalance = computed(() => Number(wallet.value?.available || 0).toFixed(2))

function formatDate(value) {
  const date = parseDateTime(value)
  if (!date) return '—'
  const pad = (number) => String(number).padStart(2, '0')
  return `${date.getFullYear()}.${pad(date.getMonth() + 1)}.${pad(date.getDate())}`
}

async function load() {
  loading.value = true
  error.value = null
  try {
    const [memberResult, walletResult] = await Promise.all([getMembership(), getWallet()])
    membership.value = memberResult || {}
    wallet.value = walletResult
    if (!plans.value.some((plan) => plan.planId === selectedPlanId.value)) {
      selectedPlanId.value = plans.value[0]?.planId || ''
    }
    await loadOrders()
  } catch (e) {
    error.value = e
  } finally {
    loading.value = false
  }
}

async function loadOrders() {
  ordersLoading.value = true
  ordersError.value = null
  try {
    if (HYBRID_MODE) {
      // 后端没有“我的会员订单列表”接口，这里不再塞 Mock 记录
      orders.value = []
      return
    }
    const page = await listMembershipOrders({ size: 20 })
    orders.value = page?.list || []
  } catch (e) {
    ordersError.value = e
  } finally {
    ordersLoading.value = false
  }
}

async function onSubscribe() {
  if (!agree.value) {
    showToast('请先勾选《会员服务协议》')
    return
  }
  const plan = selectedPlan.value
  if (Number(wallet.value?.available || 0) < Number(plan.price)) {
    showToast('钱包余额不足，先转账收款或换一个套餐')
    return
  }

  try {
    await showConfirmDialog({
      title: isActive.value ? '确认续费' : '确认开通',
      message: `${plan.name} ¥${plan.price}\n从钱包余额支付，有效期顺延 ${plan.days} 天`,
      confirmButtonText: '确认支付'
    })
  } catch (e) {
    return
  }

  submitting.value = true
  try {
    const result = await createMembershipOrder({ planId: plan.planId })
    if (result?.membership) {
      // 纯 Mock 模式仍然立即生效
      membership.value = result.membership
      showSuccessToast(`${plan.name}已开通，会员权益立即生效`)
    } else {
      // 真实后端只创建订单，等支付回调后才发放权益
      showToast('会员订单已创建，待支付回调后生效')
      orders.value = [
        {
          orderNo: result?.orderNo || '—',
          planName: plan.name,
          createdAt: new Date().toISOString().slice(0, 16).replace('T', ' '),
          payMethod: '待支付',
          amount: Number(result?.amount || plan.price).toFixed(2)
        },
        ...orders.value
      ]
    }
    const [walletResult] = await Promise.all([getWallet()])
    wallet.value = walletResult
  } catch (e) {
    showToast(e.message || '开通失败，请稍后重试')
  } finally {
    submitting.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.card__title {
  font-size: 15px;
  font-weight: 600;
  margin-bottom: 12px;
}

.member-hero {
  position: relative;
  overflow: hidden;
  padding: 20px 18px 16px;
  border-radius: 16px;
  color: #fff;
  background: linear-gradient(135deg, #5b3a1e 0%, #8f5a25 48%, #3d2a1c 100%);
  box-shadow: 0 8px 20px rgba(61, 42, 28, 0.18);
}

.member-hero::after {
  content: '';
  position: absolute;
  right: -36px;
  top: -48px;
  width: 150px;
  height: 150px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(255, 214, 138, 0.32), rgba(255, 214, 138, 0));
}

.member-hero--active {
  background: linear-gradient(135deg, #ff8a5c 0%, #ff7a45 50%, #e85c26 100%);
  box-shadow: 0 8px 24px rgba(255, 122, 69, 0.28);
}

.member-hero__top {
  position: relative;
  z-index: 1;
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.member-hero__eyebrow {
  font-size: 10px;
  letter-spacing: 2px;
  opacity: 0.75;
}

.member-hero__title {
  margin-top: 2px;
  font-size: 22px;
  font-weight: 700;
  letter-spacing: 1px;
}

.member-hero__badge {
  flex: none;
  padding: 4px 10px;
  border-radius: 999px;
  font-size: 11px;
  color: #ffe4b3;
  background: rgba(255, 255, 255, 0.16);
  border: 1px solid rgba(255, 228, 179, 0.45);
}

.member-hero__desc {
  position: relative;
  z-index: 1;
  margin: 12px 0 16px;
  font-size: 12px;
  line-height: 1.6;
  opacity: 0.9;
}

.member-hero__stats {
  position: relative;
  z-index: 1;
  display: flex;
  padding-top: 12px;
  border-top: 1px solid rgba(255, 255, 255, 0.22);
}

.member-hero__stats > div {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.member-hero__stats strong {
  font-size: 18px;
  font-weight: 700;
}

.member-hero__stats span {
  font-size: 11px;
  opacity: 0.72;
}

.benefit-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px 10px;
}

.benefit-item {
  display: flex;
  align-items: flex-start;
  gap: 8px;
}

.benefit-item__icon {
  flex: none;
  width: 30px;
  height: 30px;
  border-radius: 9px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #b56a1d;
  background: #fff4e5;
  font-size: 17px;
}

.benefit-item__text {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.benefit-item__text strong {
  font-size: 13px;
  color: var(--mida-text);
}

.benefit-item__text span {
  font-size: 11px;
  line-height: 1.5;
  color: var(--mida-text-weak);
}

.plan-list {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
}

.plan-card {
  position: relative;
  padding: 14px 6px 10px;
  border-radius: 12px;
  border: 1px solid var(--mida-border);
  background: #fafafa;
  text-align: center;
  transition: border-color 0.2s ease, background 0.2s ease;
}

.plan-card--active {
  border-color: var(--mida-primary);
  background: #fff6f0;
}

.plan-card__tag {
  position: absolute;
  top: -9px;
  left: 50%;
  transform: translateX(-50%);
  padding: 1px 7px;
  border-radius: 999px;
  font-size: 10px;
  color: #fff;
  background: var(--mida-primary);
  white-space: nowrap;
}

.plan-card__name {
  font-size: 14px;
  font-weight: 600;
}

.plan-card__price {
  margin: 6px 0 2px;
  color: #d4581a;
  font-size: 24px;
  font-weight: 700;
  line-height: 1;
}

.plan-card__price small {
  font-size: 12px;
  font-weight: 500;
}

.plan-card__origin {
  text-decoration: line-through;
}

.plan-card__unit {
  margin-top: 4px;
  font-size: 10px;
  color: var(--mida-text-weak);
}

.plan-card__check {
  position: absolute;
  right: 6px;
  bottom: 6px;
  color: var(--mida-primary);
  font-size: 15px;
}

.member-pay {
  margin-top: 16px;
  padding-top: 12px;
  border-top: 1px solid var(--mida-border);
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.member-pay__row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 13px;
}

.member-submit {
  margin-top: 14px;
  border: none;
  background: linear-gradient(90deg, #ff9a6b, #ff7a45);
  color: #fff;
  font-weight: 600;
}

.member-pay__tip {
  margin: 8px 0 0;
  line-height: 1.6;
  text-align: center;
}

.member-order {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 0;
  border-bottom: 1px solid var(--mida-border);
}

.member-order:last-child {
  border-bottom: none;
  padding-bottom: 0;
}

.member-order__main {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.member-order__main strong {
  font-size: 14px;
}

.member-order__amount {
  flex: none;
  color: #d4581a;
}

.member-notes ul {
  margin: 0;
  padding-left: 18px;
  line-height: 1.8;
}
</style>
