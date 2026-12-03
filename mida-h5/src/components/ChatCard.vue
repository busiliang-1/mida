<template>
  <div class="chat-card" :class="{ 'chat-card--receipt': isReceipt }">
    <div v-if="loading" class="chat-card__loading">
      <van-loading size="16" /> 卡片加载中
    </div>
    <div v-else-if="failed" class="chat-card__empty">
      <van-icon name="warning-o" />
      <span>卡片内容已失效</span>
    </div>
    <template v-else>
      <template v-if="isReceipt">
        <div class="chat-card__receipt-head">
          <span class="chat-card__receipt-icon"><van-icon name="success" /></span>
          <div class="chat-card__receipt-main">
            <div class="chat-card__receipt-title">{{ receiptTitle }}</div>
            <div class="chat-card__receipt-status">已收款</div>
          </div>
        </div>
        <div class="chat-card__receipt-foot">转账</div>
      </template>
      <template v-else>
        <div class="chat-card__head">
          <span class="chat-card__tag">{{ typeLabel }}</span>
          <span v-if="statusLabel" class="chat-card__status" :class="statusClass">{{ statusLabel }}</span>
        </div>
        <div class="chat-card__title">{{ title }}</div>
        <div v-for="line in lines" :key="line.label" class="chat-card__line">
          <span class="chat-card__label">{{ line.label }}</span>
          <span class="chat-card__value">{{ line.value }}</span>
        </div>
        <div class="chat-card__foot">
          <span>{{ canReceipt ? '待你处理' : footerHint }}</span>
          <div v-if="canReceipt" class="chat-card__actions">
            <van-button size="mini" plain :loading="rejecting" @click.stop="onReject">拒绝</van-button>
            <van-button size="mini" type="primary" :loading="receiving" @click.stop="onReceipt">确认收款</van-button>
          </div>
        </div>
      </template>
    </template>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { showConfirmDialog, showSuccessToast, showToast } from 'vant'
import { getChatCard } from '@/api/im'
import { confirmReceipt, rejectTransfer } from '@/api/trade'
import { useUserStore } from '@/stores/user'
import { CARD_TYPE, TRANSFER_STATUS, label as enumLabel } from '@/constants/enums'

const TRANSFER_STATUS_TEXT = {
  0: '待支付',
  1: '对方未收款',
  2: '对方已收款',
  3: '已退回',
  4: '已冻结'
}

// 收款方看到的是自己的动作和结果，不能跟付款方用同一句话
const TRANSFER_STATUS_TEXT_PAYEE = {
  0: '等对方支付',
  1: '待你收款',
  2: '已收款',
  3: '已退回',
  4: '已冻结'
}

const props = defineProps({
  cardType: { type: [Number, String], required: true },
  bizNo: { type: String, required: true }
})

const card = ref(null)
const loading = ref(false)
const failed = ref(false)
const receiving = ref(false)
const rejecting = ref(false)
const userStore = useUserStore()
let pollTimer = null

const typeLabel = computed(() => enumLabel(CARD_TYPE, Number(props.cardType), '卡片'))

const isReceipt = computed(() => Number(props.cardType) === 4)

/** 当前登录人是不是这笔转账的付款方 */
const isPayer = computed(() => {
  const payerId = card.value?.payerId
  if (!payerId) return false
  return String(payerId) === String(userStore.userId || '')
})

const receiptTitle = computed(() => {
  const data = card.value || {}
  const name = data.payerNickname || data.payeeNickname || '对方'
  const amount = data.amount
  const number = Number(amount)
  const money = amount !== undefined && amount !== null && amount !== '' && Number.isFinite(number)
    ? number.toFixed(2)
    : amount || ''
  return `来自${name}的¥${money}`
})

const title = computed(() => {
  const data = card.value || {}
  // 转账卡别把单号当标题：付款方看「转给谁」，收款方看「谁转来的」
  if (Number(props.cardType) === 2) {
    if (isPayer.value) return data.payeeNickname ? `转给${data.payeeNickname}` : '转账'
    return data.payerNickname ? `来自${data.payerNickname}的转账` : '转账'
  }
  return data.title || data.demandTitle || data.goodsTitle || data.subject || data.transferNo || props.bizNo
})

const statusLabel = computed(() => {
  const data = card.value || {}
  if (Number(props.cardType) === 2 && data.status !== undefined) {
    const textMap = isPayer.value ? TRANSFER_STATUS_TEXT : TRANSFER_STATUS_TEXT_PAYEE
    return textMap[Number(data.status)] || enumLabel(TRANSFER_STATUS, Number(data.status), '')
  }
  return data.statusText || ''
})

const statusClass = computed(() => {
  if (Number(props.cardType) !== 2) return ''
  const status = Number(card.value?.status)
  if (status === 1) return 'chat-card__status--wait'
  if (status === 2) return 'chat-card__status--done'
  return ''
})

const footerHint = computed(() => {
  if (Number(props.cardType) !== 2) return '内容实时同步'
  const status = Number(card.value?.status)
  if (status === 1) return canReceipt.value ? '点确认收款后入账' : '等对方确认收款后入账'
  if (status === 2) return isPayer.value ? '对方已收款，钱已进对方钱包' : '已收款，钱已进你的钱包'
  if (status === 3) return isPayer.value ? '已退回，钱已回到你的钱包' : '已拒绝收款，钱已退回付款方'
  return '状态会自动更新'
})

const canReceipt = computed(() => {
  if (Number(props.cardType) !== 2) return false
  if (Number(card.value?.status) !== 1) return false
  return String(card.value?.payeeId || '') === String(userStore.userId || '')
})

const lines = computed(() => {
  const data = card.value || {}
  const result = []
  if (Number(props.cardType) === 2) {
    if (data.amount !== undefined) result.push({ label: '金额', value: `¥${data.amount}` })
    if (data.remark) result.push({ label: '附言', value: data.remark })
    if (data.delayUntil) result.push({ label: '延迟至', value: formatTime(data.delayUntil) })
  } else {
    // 需求卡带上需求编号，对方才知道具体是哪一单
    if (Number(props.cardType) === 1 && (data.bizNo || props.bizNo)) {
      result.push({ label: '需求编号', value: data.bizNo || props.bizNo })
    }
    if (data.activityType) result.push({ label: '类型', value: data.activityType })
    if (data.startTime) result.push({ label: '开始', value: formatTime(data.startTime) })
    if (data.locationName) result.push({ label: '地点', value: data.locationName })
    if (data.price !== undefined) result.push({ label: '价格', value: `¥${data.price}` })
  }
  if (data.summary) result.push({ label: '说明', value: data.summary })
  return result
})

function formatTime(value) {
  if (!value) return ''
  return String(value).replace('T', ' ').slice(0, 16)
}

function stopPolling() {
  if (pollTimer) {
    clearTimeout(pollTimer)
    pollTimer = null
  }
}

function scheduleRefresh() {
  stopPolling()
  if (Number(props.cardType) !== 2) return
  if (Number(card.value?.status) !== 1) return
  pollTimer = setTimeout(async () => {
    await fetchCard(true)
    scheduleRefresh()
  }, 5000)
}

async function fetchCard(silent = false) {
  if (!silent) {
    loading.value = true
    failed.value = false
    card.value = null
  }
  try {
    const data = await getChatCard(props.cardType, props.bizNo)
    const payload = data?.card ?? data
    if (!payload || Object.keys(payload).length === 0) {
      if (!silent) failed.value = true
    } else {
      card.value = payload
      failed.value = false
    }
  } catch (e) {
    if (!silent) failed.value = true
  } finally {
    if (!silent) loading.value = false
    scheduleRefresh()
  }
}

async function onReceipt() {
  receiving.value = true
  try {
    await confirmReceipt(props.bizNo)
    card.value = { ...(card.value || {}), status: 2 }
    showSuccessToast('已收款，已回复对方')
    await fetchCard(true)
  } catch (e) {
    showToast(e.message || '收款失败')
  } finally {
    receiving.value = false
  }
}

async function onReject() {
  const ok = await showConfirmDialog({
    title: '拒绝收款',
    message: '拒绝后这笔钱会原路退回给对方，确定吗？',
    confirmButtonText: '拒绝收款',
    confirmButtonColor: '#ee0a24'
  }).then(() => true).catch(() => false)
  if (!ok) return

  rejecting.value = true
  try {
    await rejectTransfer(props.bizNo)
    card.value = { ...(card.value || {}), status: 3 }
    showToast('已拒绝收款，钱已退回对方')
    await fetchCard(true)
  } catch (e) {
    showToast(e.message || '拒绝失败')
  } finally {
    rejecting.value = false
  }
}

watch(() => [props.cardType, props.bizNo], () => fetchCard(), { immediate: true })
onBeforeUnmount(stopPolling)
</script>

<style scoped>
.chat-card {
  width: 220px;
  border-radius: 10px;
  background: #fff;
  border: 1px solid #e5e6eb;
  padding: 10px 12px;
  font-size: 12px;
  color: #1f2329;
}

.chat-card__loading,
.chat-card__empty {
  display: flex;
  align-items: center;
  gap: 6px;
  color: #86909c;
  min-height: 48px;
}

.chat-card__head {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.chat-card__tag {
  color: #ff7a45;
  font-weight: 600;
}

.chat-card__status {
  color: #86909c;
}

.chat-card__status--wait {
  color: #ff7d00;
}

.chat-card__status--done {
  color: #00b42a;
}

.chat-card__title {
  margin: 6px 0;
  font-size: 14px;
  font-weight: 600;
  line-height: 1.4;
  word-break: break-all;
}

.chat-card__line {
  display: flex;
  gap: 6px;
  line-height: 1.7;
}

.chat-card__label {
  color: #86909c;
  flex: 0 0 auto;
}

.chat-card__value {
  flex: 1;
  word-break: break-all;
}

.chat-card__foot {
  margin-top: 8px;
  padding-top: 8px;
  border-top: 1px dashed #e5e6eb;
  color: #c9cdd4;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
}

.chat-card__actions {
  display: flex;
  align-items: center;
  gap: 6px;
  flex: 0 0 auto;
}

.chat-card--receipt {
  width: 240px;
  border-color: #ffbd7a;
  background: linear-gradient(160deg, #ffe3b8 0%, #ffd09a 100%);
  color: #8a4b00;
  padding: 12px 13px 10px;
}

.chat-card__receipt-head {
  display: flex;
  align-items: center;
  gap: 10px;
}

.chat-card__receipt-icon {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 38px;
  height: 38px;
  flex: none;
  border: 2px solid rgba(255, 255, 255, 0.9);
  border-radius: 50%;
  color: #fff;
  font-size: 22px;
  background: rgba(255, 255, 255, 0.16);
}

.chat-card__receipt-main {
  min-width: 0;
}

.chat-card__receipt-title {
  font-size: 14px;
  font-weight: 600;
  line-height: 1.4;
  word-break: break-all;
}

.chat-card__receipt-status {
  margin-top: 3px;
  font-size: 12px;
  color: #a45a00;
}

.chat-card__receipt-foot {
  margin-top: 10px;
  padding-top: 8px;
  border-top: 1px solid rgba(255, 255, 255, 0.6);
  font-size: 11px;
  color: #a45a00;
}
</style>
