<template>
  <div class="chat-card">
    <div v-if="loading" class="chat-card__loading">
      <van-loading size="16" /> 卡片加载中
    </div>
    <div v-else-if="failed" class="chat-card__empty">
      <van-icon name="warning-o" />
      <span>卡片内容已失效</span>
    </div>
    <div v-else class="chat-card__body">
      <div class="chat-card__head">
        <span class="chat-card__tag">{{ typeLabel }}</span>
        <span v-if="statusLabel" class="chat-card__status">{{ statusLabel }}</span>
      </div>
      <div class="chat-card__title">{{ title }}</div>
      <div v-for="line in lines" :key="line.label" class="chat-card__line">
        <span class="chat-card__label">{{ line.label }}</span>
        <span class="chat-card__value">{{ line.value }}</span>
      </div>
      <div class="chat-card__foot">仅展示服务端渲染结果</div>
    </div>
  </div>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { getChatCard } from '@/api/im'
import { CARD_TYPE, TRANSFER_STATUS, label as enumLabel } from '@/constants/enums'

const props = defineProps({
  cardType: { type: [Number, String], required: true },
  bizNo: { type: String, required: true }
})

const card = ref(null)
const loading = ref(false)
const failed = ref(false)

const typeLabel = computed(() => enumLabel(CARD_TYPE, Number(props.cardType), '卡片'))

const title = computed(() => {
  const data = card.value || {}
  return data.title || data.demandTitle || data.goodsTitle || data.subject || data.transferNo || props.bizNo
})

const statusLabel = computed(() => {
  const data = card.value || {}
  if (Number(props.cardType) === 2 && data.status !== undefined) {
    return enumLabel(TRANSFER_STATUS, Number(data.status), '')
  }
  return data.statusText || ''
})

const lines = computed(() => {
  const data = card.value || {}
  const result = []
  if (Number(props.cardType) === 2) {
    if (data.amount !== undefined) result.push({ label: '金额', value: `¥${data.amount}` })
    if (data.remark) result.push({ label: '附言', value: data.remark })
    if (data.delayUntil) result.push({ label: '延迟至', value: formatTime(data.delayUntil) })
  } else {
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

async function fetchCard() {
  loading.value = true
  failed.value = false
  card.value = null
  try {
    const data = await getChatCard(props.cardType, props.bizNo)
    const payload = data?.card ?? data
    if (!payload || Object.keys(payload).length === 0) {
      failed.value = true
    } else {
      card.value = payload
    }
  } catch (e) {
    failed.value = true
  } finally {
    loading.value = false
  }
}

watch(() => [props.cardType, props.bizNo], fetchCard, { immediate: true })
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
}
</style>
