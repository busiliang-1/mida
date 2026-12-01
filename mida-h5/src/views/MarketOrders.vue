<template>
  <div class="page market-orders">
    <van-nav-bar title="我的二手" left-arrow fixed placeholder @click-left="router.back()" />

    <van-tabs v-model:active="tab" sticky offset-top="46" @change="onTabChange">
      <van-tab title="我买到的" name="buy">
        <div v-if="tab === 'buy'" class="section">
          <CursorList
            ref="buyRef"
            :fetcher="fetchBuyOrders"
            row-key="orderNo"
            empty-text="还没有买过二手，去市场逛逛"
          >
            <template #item="{ item }">
              <div class="card order-card">
                <div class="order-card__head">
                  <span class="order-card__no">{{ item.orderNo }}</span>
                  <van-tag :color="statusColor(item.status)" plain>{{ statusText(item.status) }}</van-tag>
                </div>
                <div class="order-card__title">{{ item.itemTitle }}</div>
                <div class="order-card__meta">
                  <span>卖家 {{ item.sellerName }}</span>
                  <span>{{ shortTime(item.createdAt) }}</span>
                </div>
                <div class="order-card__foot">
                  <div class="order-card__amount amount">¥{{ item.amount }}</div>
                  <div class="order-card__actions">
                    <van-button
                      v-if="Number(item.status) === 1"
                      size="small"
                      plain
                      round
                      @click="onCancel(item)"
                    >
                      取消
                    </van-button>
                    <van-button
                      v-if="Number(item.status) === 1"
                      size="small"
                      type="primary"
                      round
                      :loading="acting === item.orderNo"
                      @click="onPay(item)"
                    >
                      去支付
                    </van-button>
                    <van-button
                      v-if="Number(item.status) === 3"
                      size="small"
                      type="primary"
                      round
                      :loading="acting === item.orderNo"
                      @click="onReceipt(item)"
                    >
                      确认收货
                    </van-button>
                    <span v-if="Number(item.status) === 2 && item.offline" class="muted">待线下确认交易</span>
                    <span v-else-if="Number(item.status) === 2" class="muted">等卖家发货</span>
                  </div>
                </div>
              </div>
            </template>
          </CursorList>
        </div>
      </van-tab>

      <van-tab title="我卖出的" name="sell">
        <div v-if="tab === 'sell'" class="section">
          <CursorList
            ref="sellRef"
            :fetcher="fetchSellOrders"
            row-key="orderNo"
            empty-text="还没有卖出记录，发布闲置后等买家"
          >
            <template #item="{ item }">
              <div class="card order-card">
                <div class="order-card__head">
                  <span class="order-card__no">{{ item.orderNo }}</span>
                  <van-tag :color="statusColor(item.status)" plain>{{ statusText(item.status) }}</van-tag>
                </div>
                <div class="order-card__title">{{ item.itemTitle }}</div>
                <div class="order-card__meta">
                  <span>买家 {{ item.buyerName }}</span>
                  <span>{{ shortTime(item.createdAt) }}</span>
                </div>
                <div class="order-card__foot">
                  <div class="order-card__amount amount">¥{{ item.amount }}</div>
                  <div class="order-card__actions">
                    <van-button
                      v-if="Number(item.status) === 2 && !item.offline"
                      size="small"
                      type="primary"
                      round
                      :loading="acting === item.orderNo"
                      @click="onShip(item)"
                    >
                      去发货
                    </van-button>
                    <van-button
                      v-else-if="Number(item.status) === 2 && item.offline"
                      size="small"
                      type="primary"
                      round
                      :loading="acting === item.orderNo"
                      @click="onConfirmOffline(item)"
                    >
                      确认完成
                    </van-button>
                    <span v-if="Number(item.status) === 3" class="muted">等买家收货</span>
                    <span v-if="Number(item.status) === 4" class="muted">交易完成</span>
                  </div>
                </div>
              </div>
            </template>
          </CursorList>
        </div>
      </van-tab>

      <van-tab title="我发布的" name="items">
        <div v-if="tab === 'items'" class="section">
          <div class="items-head">
            <span class="muted">在售、已售出和已下架都在这里</span>
            <van-button size="small" type="primary" plain round @click="router.push('/market/publish')">
              发布新闲置
            </van-button>
          </div>
          <CursorList
            ref="itemRef"
            :fetcher="fetchMyItems"
            row-key="itemId"
            empty-text="还没有发布过闲置"
          >
            <template #item="{ item }">
              <div class="card order-card">
                <div class="order-card__head">
                  <span class="order-card__no">{{ item.category }} · {{ item.condition }}</span>
                  <van-tag :color="itemStatusColor(item.status)" plain>{{ itemStatusText(item.status) }}</van-tag>
                </div>
                <div class="order-card__title" @click="router.push(`/market/${item.itemId}`)">
                  {{ item.title }}
                </div>
                <div class="order-card__meta">
                  <span>{{ item.viewCount || 0 }} 人看过</span>
                  <span>{{ shortTime(item.createdAt) }}</span>
                </div>
                <div class="order-card__foot">
                  <div class="order-card__amount amount">¥{{ item.price }}</div>
                  <div class="order-card__actions">
                    <van-button
                      v-if="Number(item.status) === 1"
                      size="small"
                      plain
                      round
                      :loading="acting === item.itemId"
                      @click="onToggleItem(item, 3)"
                    >
                      下架
                    </van-button>
                    <van-button
                      v-if="Number(item.status) === 3"
                      size="small"
                      type="primary"
                      plain
                      round
                      :loading="acting === item.itemId"
                      @click="onToggleItem(item, 1)"
                    >
                      重新上架
                    </van-button>
                    <span v-if="Number(item.status) === 2" class="muted">已售出</span>
                  </div>
                </div>
              </div>
            </template>
          </CursorList>
        </div>
      </van-tab>
    </van-tabs>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showConfirmDialog, showSuccessToast, showToast } from 'vant'
import CursorList from '@/components/CursorList.vue'
import {
  cancelSecondhandOrder,
  confirmOfflineOrder,
  confirmSecondhandOrder,
  listSecondhandItems,
  listSecondhandOrders,
  paySecondhandOrder,
  shipSecondhandOrder,
  updateSecondhandItem
} from '@/api/secondhand'
import {
  SECONDHAND_ITEM_STATUS,
  SECONDHAND_ORDER_STATUS,
  itemStatusColor,
  orderStatusColor
} from '@/constants/secondhand'
import { label as enumLabel } from '@/constants/enums'
import { useUserStore } from '@/stores/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const tab = ref(['buy', 'sell', 'items'].includes(String(route.query.tab)) ? String(route.query.tab) : 'buy')
const buyRef = ref(null)
const sellRef = ref(null)
const itemRef = ref(null)
const acting = ref('')

function fetchBuyOrders({ cursor, size }) {
  return listSecondhandOrders({ cursor, size, role: 'buyer' })
}

function fetchSellOrders({ cursor, size }) {
  return listSecondhandOrders({ cursor, size, role: 'seller' })
}

async function fetchMyItems({ cursor, size }) {
  // 后端没有“只看我发布的”参数，这里拉全量后按当前登录用户过滤
  const page = await listSecondhandItems({ cursor, size })
  const list = (page?.list || []).filter(
    (item) => String(item.sellerId) === String(userStore.userId)
  )
  return { ...page, list }
}

function statusText(status) {
  return enumLabel(SECONDHAND_ORDER_STATUS, Number(status), '—')
}

function statusColor(status) {
  return orderStatusColor(status)
}

function itemStatusText(status) {
  return enumLabel(SECONDHAND_ITEM_STATUS, Number(status), '—')
}

function shortTime(value) {
  return value ? String(value).replace('T', ' ').slice(5, 16) : ''
}

function refreshCurrent() {
  const map = { buy: buyRef, sell: sellRef, items: itemRef }
  map[tab.value]?.value?.refresh()
}

function onTabChange() {
  refreshCurrent()
}

async function onPay(order) {
  acting.value = order.orderNo
  try {
    await paySecondhandOrder(order.orderNo)
    showSuccessToast('支付成功，等卖家发货')
    refreshCurrent()
  } catch (e) {
    showToast(e.message || '支付失败')
  } finally {
    acting.value = ''
  }
}

async function onCancel(order) {
  try {
    await showConfirmDialog({ title: '取消订单', message: '确定取消这笔待付款订单吗？' })
  } catch (e) {
    return
  }
  acting.value = order.orderNo
  try {
    await cancelSecondhandOrder(order.orderNo)
    showSuccessToast('订单已取消')
    refreshCurrent()
  } catch (e) {
    showToast(e.message || '取消失败')
  } finally {
    acting.value = ''
  }
}

async function onShip(order) {
  acting.value = order.orderNo
  try {
    await shipSecondhandOrder(order.orderNo)
    showSuccessToast('已发货，等买家确认收货')
    refreshCurrent()
  } catch (e) {
    showToast(e.message || '发货失败')
  } finally {
    acting.value = ''
  }
}

async function onConfirmOffline(order) {
  try {
    await showConfirmDialog({
      title: '确认完成',
      message: '线下已经交货并收到钱吗？确认后这笔闲置交易就结束。'
    })
  } catch (e) {
    return
  }
  acting.value = order.orderNo
  try {
    await confirmOfflineOrder(order.orderId)
    showSuccessToast('交易已完成')
    refreshCurrent()
  } catch (e) {
    showToast(e.message || '确认失败')
  } finally {
    acting.value = ''
  }
}

async function onReceipt(order) {
  try {
    await showConfirmDialog({ title: '确认收货', message: '确认已经收到货并验过吗？确认后钱会结算给卖家。' })
  } catch (e) {
    return
  }
  acting.value = order.orderNo
  try {
    await confirmSecondhandOrder(order.orderNo)
    showSuccessToast('交易完成')
    refreshCurrent()
  } catch (e) {
    showToast(e.message || '确认收货失败')
  } finally {
    acting.value = ''
  }
}

async function onToggleItem(item, status) {
  acting.value = item.itemId
  try {
    await updateSecondhandItem(item.itemId, { status })
    showSuccessToast(status === 1 ? '已重新上架' : '已下架')
    refreshCurrent()
  } catch (e) {
    showToast(e.message || '操作失败')
  } finally {
    acting.value = ''
  }
}

</script>

<style scoped>
.section {
  padding-top: 10px;
}

.items-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 10px;
}

.order-card {
  padding: 12px 14px;
}

.order-card__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.order-card__no {
  font-size: 11px;
  color: var(--mida-text-weak);
}

.order-card__title {
  margin-top: 8px;
  font-size: 14px;
  font-weight: 600;
  line-height: 1.45;
}

.order-card__meta {
  display: flex;
  justify-content: space-between;
  gap: 8px;
  margin-top: 6px;
  font-size: 11px;
  color: var(--mida-text-weak);
}

.order-card__foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-top: 10px;
  padding-top: 8px;
  border-top: 1px dashed var(--mida-border);
}

.order-card__amount {
  color: #e8590c;
  font-size: 15px;
}

.order-card__actions {
  display: flex;
  align-items: center;
  gap: 6px;
}
</style>
