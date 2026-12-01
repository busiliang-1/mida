<template>
  <div class="page value-added">
    <van-nav-bar title="增值服务" left-arrow fixed placeholder @click-left="router.back()" />

    <div class="section">
      <div class="value-hero">
        <div class="value-hero__eyebrow">MIDA BOOST</div>
        <h1>让同城的人先看到你</h1>
        <p>置顶适合临时找搭子，曝光适合发布闲置和长期需求。下单后由后端生成订单。</p>
        <div class="value-hero__prices">
          <div>
            <strong>¥6</strong>
            <span>置顶一次</span>
          </div>
          <div>
            <strong>¥12</strong>
            <span>曝光一次</span>
          </div>
        </div>
      </div>
    </div>

    <div class="section">
      <div class="card">
        <div class="value-block__title">选一个服务</div>
        <div class="value-types">
          <button
            v-for="item in VALUE_ADDED_TYPES"
            :key="item.type"
            type="button"
            class="value-type"
            :class="{ 'is-active': type === item.type }"
            @click="type = item.type"
          >
            <span class="value-type__icon" :style="{ background: item.background, color: item.color }">
              <van-icon :name="item.icon" />
            </span>
            <span class="value-type__main">
              <strong>{{ item.name }}</strong>
              <span>{{ item.desc }}</span>
            </span>
            <span class="value-type__price">¥{{ item.price }}</span>
          </button>
        </div>
      </div>
    </div>

    <div class="section">
      <div class="card">
        <div class="value-block__title">要推广哪一条</div>
        <div class="value-target">
          <div class="value-target__chips">
            <button
              type="button"
              :class="{ 'is-active': targetType === 'demand' }"
              @click="targetType = 'demand'"
            >
              需求
            </button>
            <button
              type="button"
              :class="{ 'is-active': targetType === 'goods' }"
              @click="targetType = 'goods'"
            >
              闲置
            </button>
          </div>
          <van-field
            v-model="targetId"
            type="digit"
            :placeholder="targetType === 'demand' ? '填需求 ID，比如 2127…' : '填商品 ID，比如 2127…'"
            clearable
          />
          <p class="muted value-target__tip">
            后端没有“我的需求列表 / 只看我发布的”接口，所以这里填目标 ID。填错不会报错，但也不会作用到对应内容。
          </p>
        </div>
      </div>
    </div>

    <div class="section">
      <div class="card value-summary">
        <div class="value-summary__row">
          <span>服务</span>
          <strong>{{ selectedType.name }}</strong>
        </div>
        <div class="value-summary__row">
          <span>目标</span>
          <strong>{{ targetType === 'demand' ? '需求' : '闲置' }} {{ targetId || '未填' }}</strong>
        </div>
        <div class="value-summary__row">
          <span>金额</span>
          <strong class="value-summary__amount">¥{{ selectedType.price }}</strong>
        </div>
        <van-button
          block
          round
          type="primary"
          :loading="submitting"
          :disabled="!targetId"
          @click="submit"
        >
          创建订单 · ¥{{ selectedType.price }}
        </van-button>
        <p class="muted value-summary__tip">
          后端目前只创建订单，没有真实收银台，也不会把目标内容置顶或曝光；订单会停在“待支付”。
        </p>
      </div>
    </div>

    <div v-if="order" class="section">
      <div class="card value-order">
        <div class="value-order__head">
          <div>
            <strong>订单已创建</strong>
            <span class="muted">{{ order.orderNo }}</span>
          </div>
          <van-tag :color="statusColor" plain>{{ statusText }}</van-tag>
        </div>
        <div class="value-order__rows">
          <div><span>金额</span><strong>¥{{ Number(order.amount || 0).toFixed(2) }}</strong></div>
          <div><span>服务</span><strong>{{ selectedType.name }}</strong></div>
          <div><span>目标</span><strong>{{ targetType === 'demand' ? '需求' : '闲置' }} {{ targetId }}</strong></div>
        </div>
        <div class="value-order__actions">
          <van-button size="small" plain type="primary" :loading="statusLoading" @click="refreshStatus">
            刷新支付状态
          </van-button>
          <span class="muted">支付回调接通后，这里会自动变成“已支付”</span>
        </div>
      </div>
    </div>

    <div class="section">
      <div class="card value-notes">
        <div class="value-block__title">说明</div>
        <ul class="muted">
          <li>置顶和曝光是增值订单，下单后需输入支付密码才会扣款生效。</li>
          <li>价格以后端固定值为准（置顶 6 元、曝光 12 元），页面仅做展示。</li>
          <li>订单号重复提交会沿用同一单，不会重复扣款。</li>
        </ul>
      </div>
    </div>

    <PayPasswordDialog
      v-model:show="payDialogShow"
      title="增值服务支付密码"
      :amount="order?.amount"
      tip="支付成功后置顶/曝光权益立即生效。"
      @confirm="onPayConfirm"
    />
  </div>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showSuccessToast, showToast } from 'vant'
import PayPasswordDialog from '@/components/PayPasswordDialog.vue'
import { createValueAddedOrder, getOrderStatus } from '@/api/valueAdded'
import { payOrder } from '@/api/trade'
import { VALUE_ADDED_TYPES } from '@/constants/social'
import { toastPayFailure } from '@/utils/payError'

const route = useRoute()
const router = useRouter()

const type = ref(Number(route.query.type) === 2 ? 2 : 1)
const targetType = ref(route.query.targetType === 'goods' ? 'goods' : 'demand')
const targetId = ref(String(route.query.targetId || ''))
const submitting = ref(false)
const statusLoading = ref(false)
const order = ref(null)
const orderStatus = ref(0)
const payDialogShow = ref(false)

const selectedType = computed(() => VALUE_ADDED_TYPES.find((item) => item.type === type.value) || VALUE_ADDED_TYPES[0])
const statusText = computed(() => {
  const value = Number(orderStatus.value)
  if (value === 2) return '已支付'
  if (value === 1) return '支付中'
  return '待支付'
})
const statusColor = computed(() => (Number(orderStatus.value) === 2 ? '#0f9f6e' : '#b76e00'))

watch(type, () => {
  if (order.value) {
    order.value = null
    orderStatus.value = 0
  }
})

async function submit() {
  if (!targetId.value) {
    showToast('先填目标 ID')
    return
  }
  submitting.value = true
  try {
    const result = await createValueAddedOrder({ type: type.value, targetId: targetId.value.trim() })
    order.value = result || null
    orderStatus.value = Number(result?.status || 0)
    // 建单后立即要求支付密码，避免出现"订单已创建但永远待支付"
    payDialogShow.value = true
  } catch (e) {
    showToast(e.message || '下单失败')
  } finally {
    submitting.value = false
  }
}

async function onPayConfirm(payPassword) {
  if (!order.value?.orderNo) return
  submitting.value = true
  try {
    await payOrder({ orderNo: order.value.orderNo, payPassword })
    payDialogShow.value = false
    orderStatus.value = 2
    showSuccessToast('支付成功，权益已生效')
  } catch (e) {
    toastPayFailure(e, e.message || '支付失败')
  } finally {
    submitting.value = false
  }
}

async function refreshStatus() {
  if (!order.value?.orderNo) return
  statusLoading.value = true
  try {
    const result = await getOrderStatus(order.value.orderNo)
    orderStatus.value = Number(result?.status ?? result ?? 0)
    showToast(statusText.value === '已支付' ? '已支付' : `当前状态：${statusText.value}`)
  } catch (e) {
    showToast(e.message || '查询失败')
  } finally {
    statusLoading.value = false
  }
}
</script>

<style scoped>
.value-added {
  padding-bottom: 24px;
}

.value-hero {
  position: relative;
  overflow: hidden;
  padding: 20px 18px 16px;
  border-radius: 18px;
  color: #fff;
  background: linear-gradient(135deg, #5b3a1e 0%, #a45a24 48%, #3d2a1c 100%);
  box-shadow: 0 10px 26px rgba(61, 42, 28, 0.2);
}

.value-hero::after {
  content: '';
  position: absolute;
  right: -40px;
  top: -56px;
  width: 160px;
  height: 160px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(255, 214, 138, 0.32), rgba(255, 214, 138, 0));
}

.value-hero__eyebrow {
  position: relative;
  z-index: 1;
  font-size: 10px;
  letter-spacing: 2px;
  opacity: 0.7;
}

.value-hero h1 {
  position: relative;
  z-index: 1;
  margin: 4px 0 0;
  font-size: 22px;
  letter-spacing: 0.4px;
}

.value-hero p {
  position: relative;
  z-index: 1;
  margin: 8px 0 0;
  font-size: 12px;
  line-height: 1.65;
  opacity: 0.86;
}

.value-hero__prices {
  position: relative;
  z-index: 1;
  display: flex;
  gap: 22px;
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px solid rgba(255, 255, 255, 0.22);
}

.value-hero__prices > div {
  display: flex;
  align-items: baseline;
  gap: 6px;
}

.value-hero__prices strong {
  font-size: 20px;
}

.value-hero__prices span {
  font-size: 11px;
  opacity: 0.76;
}

.value-block__title {
  margin-bottom: 10px;
  font-size: 15px;
  font-weight: 600;
}

.value-types {
  display: flex;
  flex-direction: column;
  gap: 9px;
}

.value-type {
  display: flex;
  align-items: center;
  gap: 11px;
  padding: 12px;
  border: 1px solid var(--mida-border);
  border-radius: 12px;
  background: #fafafa;
  text-align: left;
  font-family: inherit;
  cursor: pointer;
}

.value-type.is-active {
  border-color: var(--mida-primary);
  background: #fff6f0;
}

.value-type__icon {
  flex: none;
  width: 40px;
  height: 40px;
  border-radius: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 21px;
}

.value-type__main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.value-type__main strong {
  font-size: 14px;
}

.value-type__main span {
  font-size: 11.5px;
  line-height: 1.5;
  color: var(--mida-text-weak);
}

.value-type__price {
  flex: none;
  color: #d4581a;
  font-size: 17px;
  font-weight: 700;
}

.value-target__chips {
  display: flex;
  gap: 8px;
  margin-bottom: 8px;
}

.value-target__chips button {
  padding: 6px 14px;
  border: 1px solid var(--mida-border);
  border-radius: 999px;
  background: #fff;
  color: #626a75;
  font-size: 12px;
  font-family: inherit;
  cursor: pointer;
}

.value-target__chips button.is-active {
  border-color: transparent;
  background: var(--mida-primary);
  color: #fff;
}

.value-target :deep(.van-cell) {
  padding: 9px 12px;
  border-radius: 10px;
  background: #f5f6f8;
}

.value-target__tip {
  margin: 8px 0 0;
  line-height: 1.55;
}

.value-summary__row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 7px 0;
  font-size: 13px;
  color: #4e5969;
}

.value-summary__row strong {
  color: #1f2329;
}

.value-summary__amount {
  color: #d4581a !important;
  font-size: 18px;
}

.value-summary :deep(.van-button) {
  margin-top: 10px;
}

.value-summary__tip {
  margin: 8px 0 0;
  line-height: 1.55;
  text-align: center;
}

.value-order__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;
}

.value-order__head > div {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.value-order__head strong {
  font-size: 15px;
}

.value-order__head .muted {
  word-break: break-all;
}

.value-order__rows {
  display: flex;
  flex-direction: column;
  gap: 7px;
  margin: 12px 0;
  padding: 10px 0;
  border-top: 1px solid #f1f2f4;
  border-bottom: 1px solid #f1f2f4;
}

.value-order__rows > div {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 12.5px;
  color: #626a75;
}

.value-order__rows strong {
  color: #1f2329;
}

.value-order__actions {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
}

.value-order__actions .muted {
  line-height: 1.5;
}

.value-notes ul {
  margin: 0;
  padding-left: 18px;
  line-height: 1.8;
}
</style>
