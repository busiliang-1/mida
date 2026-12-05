<template>
  <div class="page pay-records">
    <van-nav-bar title="支付记录" left-arrow fixed placeholder @click-left="router.back()" />

    <div class="section">
      <p class="muted pay-records__tip">会员、增值服务、二手成交、钱包充值都记在这一条流水里，按支付时间倒序。</p>
    </div>

    <div class="section">
      <CursorList
        ref="listRef"
        :fetcher="fetchPage"
        row-key="payNo"
        empty-text="还没有支付记录"
      >
        <template #item="{ item }">
          <div class="card pay-item">
            <div class="pay-item__top">
              <span class="pay-item__title">{{ item.title || typeText(item.orderType) }}</span>
              <span class="pay-item__amount amount">¥{{ formatAmount(item.amount) }}</span>
            </div>
            <div class="pay-item__meta">
              <van-tag size="mini" plain type="primary">{{ typeText(item.orderType) }}</van-tag>
              <span class="muted pay-item__no">{{ item.payNo }}</span>
            </div>
            <div class="pay-item__foot">
              <span class="muted">{{ formatTime(item.paidAt) }}</span>
              <span class="muted">订单 {{ item.orderNo }}</span>
            </div>
          </div>
        </template>
      </CursorList>
    </div>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import CursorList from '@/components/CursorList.vue'
import { listPayRecords } from '@/api/trade'

const router = useRouter()
const listRef = ref(null)

const TYPE_TEXT = { 1: '会员', 2: '增值服务', 3: '二手', 4: '钱包充值' }

function fetchPage({ cursor, size }) {
  return listPayRecords({ cursor, size })
}

function typeText(type) {
  return TYPE_TEXT[Number(type)] || '其他'
}

function formatAmount(value) {
  return Number(value ?? 0).toFixed(2)
}

function formatTime(value) {
  if (!value) return ''
  // paidAt 后端给的是毫秒时间戳，不处理会直接显示成一串数字
  if (typeof value === 'number' || /^\d{12,13}$/.test(String(value))) {
    const d = new Date(Number(value))
    const p = (n) => String(n).padStart(2, '0')
    return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}`
  }
  return String(value).replace('T', ' ').slice(0, 16)
}
</script>

<style scoped>
.pay-records__tip {
  font-size: 12px;
  line-height: 1.6;
}

.pay-item__top {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
}

.pay-item__title {
  font-weight: 600;
  color: var(--mida-text-strong, #1f2329);
}

.pay-item__amount {
  font-size: 16px;
  font-weight: 600;
}

.pay-item__meta {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 6px;
}

.pay-item__no {
  font-size: 12px;
  word-break: break-all;
}

.pay-item__foot {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  margin-top: 6px;
  font-size: 12px;
}
</style>
