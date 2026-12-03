<template>
  <div class="page mydemands">
    <van-nav-bar title="我的需求" left-arrow fixed placeholder @click-left="router.back()">
      <template #right>
        <span class="mydemands__new" @click="router.push('/publish')">发需求</span>
      </template>
    </van-nav-bar>

    <div class="mydemands__hint">
      审核中、已成团、已关闭的需求都在这，点卡片看详情和报名情况
    </div>

    <CursorList
      ref="listRef"
      :fetcher="fetchMine"
      row-key="demandId"
      empty-text="你还没有发布过需求"
    >
      <template #item="{ item }">
        <div class="mine-card" @click="goDetail(item)">
          <div class="mine-card__head">
            <span class="mine-card__title">{{ item.title }}</span>
            <span class="mine-card__status" :style="{ color: statusColor(item.status) }">
              {{ statusText(item.status) }}
            </span>
          </div>
          <div class="mine-card__meta">
            <span>{{ item.activityType || '未分类' }}</span>
            <span>{{ formatTime(item.startTime) }}</span>
            <span>{{ item.locationName }}</span>
            <span>{{ item.joinedCount || 0 }}/{{ item.needCount }} 人</span>
          </div>
          <div v-if="Number(item.status) === 6 && item.auditRemark" class="mine-card__audit">
            驳回原因：{{ item.auditRemark }}
          </div>
          <div class="mine-card__foot">
            <span class="muted">编号 {{ item.demandId }}</span>
            <span class="mine-card__more">查看详情 ›</span>
          </div>
        </div>
      </template>
    </CursorList>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import CursorList from '@/components/CursorList.vue'
import { listMyDemands } from '@/api/demand'
import { DEMAND_STATUS, DEMAND_STATUS_COLOR } from '@/constants/enums'

const router = useRouter()
const listRef = ref(null)

function fetchMine({ cursor, size }) {
  return listMyDemands({ cursor, size })
}

function statusText(status) {
  return DEMAND_STATUS[Number(status)] || '未知'
}

function statusColor(status) {
  return DEMAND_STATUS_COLOR[Number(status)] || '#86909c'
}

function formatTime(value) {
  if (!value) return '时间待定'
  if (typeof value === 'number' || /^\d{12,}$/.test(String(value))) {
    const d = new Date(Number(value))
    if (!Number.isNaN(d.getTime())) {
      const p = (n) => String(n).padStart(2, '0')
      return `${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}`
    }
  }
  return String(value).replace('T', ' ').slice(5, 16)
}

function goDetail(item) {
  router.push(`/demand/${item.demandId}`)
}
</script>

<style scoped>
.mydemands {
  padding-bottom: 24px;
}

.mydemands__new {
  font-size: 13px;
  color: var(--mida-primary, #ff6b00);
}

.mydemands__hint {
  padding: 10px 16px 4px;
  font-size: 12px;
  color: #86909c;
}

.mine-card {
  background: #fff;
  border-radius: var(--mida-radius, 14px);
  padding: 14px 14px 10px;
  box-shadow: var(--mida-shadow, 0 8px 24px rgba(31, 35, 41, 0.06));
}

.mine-card + .mine-card {
  margin-top: 10px;
}

.mine-card__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.mine-card__title {
  flex: 1;
  min-width: 0;
  font-size: 15px;
  font-weight: 600;
  color: #1f2329;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.mine-card__status {
  flex: none;
  font-size: 12px;
  font-weight: 600;
}

.mine-card__meta {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 12px;
  margin-top: 8px;
  font-size: 12px;
  color: #4e5969;
}

.mine-card__audit {
  margin-top: 8px;
  padding: 8px 10px;
  border-radius: 8px;
  background: #fef0f0;
  color: #d93026;
  font-size: 12px;
  line-height: 1.6;
}

.mine-card__foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 10px;
  padding-top: 8px;
  border-top: 1px dashed #e5e6eb;
  font-size: 12px;
}

.mine-card__more {
  color: #86909c;
}
</style>
