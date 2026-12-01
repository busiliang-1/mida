<template>
  <div class="page plaza">
    <van-nav-bar title="需求广场" fixed placeholder>
      <template #left>
        <span class="plaza__auth" @click="router.push('/auth')">
          <van-icon name="shield-o" />
          {{ levelText }}
        </span>
      </template>
      <template #right>
        <span class="plaza__feed" @click="router.push('/feed')">
          <van-icon name="notes-o" />
          动态
        </span>
      </template>
    </van-nav-bar>

    <div class="plaza__filters">
      <div class="plaza__city" @click="cityPicker = true">
        <van-icon name="location-o" />
        <span>{{ cityLabel }}</span>
        <van-icon name="arrow-down" class="plaza__caret" />
      </div>
      <button class="plaza__refresh" type="button" @click="listRef?.refresh()">
        <van-icon name="replay" />
        刷新
      </button>
    </div>

    <div class="plaza__types">
      <button
        type="button"
        class="plaza__type"
        :class="{ 'plaza__type--active': !activityType }"
        @click="clearType"
      >
        全部
      </button>
      <button
        v-for="type in types"
        :key="type"
        type="button"
        class="plaza__type"
        :class="{ 'plaza__type--active': activityType === type }"
        @click="toggleType(type)"
      >
        <van-icon :name="typeMeta(type).icon" />
        {{ type }}
      </button>
      <button
        type="button"
        class="plaza__type"
        :class="{ 'plaza__type--active': isMarket }"
        @click="toggleMarket"
      >
        <van-icon name="shop-o" />
        二手
      </button>
    </div>

    <div class="plaza__section-head">
      <span class="plaza__section-title">{{ isMarket ? '在售闲置' : '正在招募' }}</span>
      <span class="plaza__section-note">{{ isMarket ? '同城 · 面交更放心' : '同城 · 实时更新' }}</span>
    </div>

    <div v-if="isMarket" class="section plaza__list">
      <CursorList
        ref="marketListRef"
        :fetcher="fetchMarketPage"
        row-key="goodsId"
        :columns="2"
        empty-text="这个城市还没有在售的闲置"
      >
        <template #item="{ item }">
          <div class="card goods-card" @click="router.push(`/market/${item.goodsId}`)">
            <div class="goods-card__cover">
              <img v-if="item.imageUrl" :src="item.imageUrl" :alt="item.title" />
              <van-icon v-else name="photo-o" />
            </div>
            <div class="goods-card__title">{{ item.title }}</div>
            <div class="goods-card__foot">
              <span class="goods-card__price">￥{{ item.price }}</span>
              <span class="muted">{{ item.category || '闲置' }}</span>
            </div>
          </div>
        </template>
      </CursorList>
      <div class="plaza__more" @click="router.push('/market')">
        进入二手市场，看全部闲置 <van-icon name="arrow" />
      </div>
    </div>

    <div v-else class="section plaza__list">
      <CursorList
        ref="listRef"
        :fetcher="fetchPage"
        row-key="demandId"
        :columns="2"
        empty-text="这个筛选下还没有需求，换个城市或类型看看"
      >
        <template #item="{ item }">
          <div class="card demand-card" @click="router.push(`/demand/${item.demandId}`)">
            <div class="demand-card__head">
              <div
                class="demand-card__icon"
                :style="{ background: typeMeta(item.activityType).background, color: typeMeta(item.activityType).color }"
              >
                <van-icon :name="typeMeta(item.activityType).icon" />
              </div>
              <div class="demand-card__title">{{ item.title }}</div>
            </div>
            <div class="demand-card__tags">
              <van-tag :color="statusColor(item.status)" plain>{{ statusText(item.status) }}</van-tag>
              <van-tag v-if="isMine(item)" type="primary" plain>我发布</van-tag>
            </div>
            <div class="demand-card__meta">
              <span>{{ item.activityType }}</span>
              <span>{{ formatTime(item.startTime) }}</span>
            </div>
            <div class="demand-card__place">
              <van-icon name="location-o" />
              <span>{{ item.locationName || '地点待定' }}</span>
            </div>
            <div class="demand-card__foot">
              <div class="demand-card__facts">
                <span>
                  <van-icon name="friends-o" />
                  {{ item.joinedCount ?? 1 }}/{{ item.needCount }} 人
                </span>
                <span class="demand-card__fee">{{ feeText(item.feeMode) }}</span>
              </div>
              <van-icon name="arrow" class="demand-card__arrow" />
            </div>
          </div>
        </template>
      </CursorList>
    </div>

    <div class="plaza__fab">
      <van-button type="primary" round icon="edit" @click="onPublish">发需求</van-button>
    </div>

    <TabBar />

    <CityPicker v-model:show="cityPicker" :value="cityCode" @select="onSelectCity" />
  </div>
</template>

<script setup>
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { listSecondhandItems } from '@/api/secondhand'
import { showToast } from 'vant'
import CursorList from '@/components/CursorList.vue'
import CityPicker from '@/components/CityPicker.vue'
import TabBar from '@/components/TabBar.vue'
import { pageDemands } from '@/api/demand'
import { useUserStore } from '@/stores/user'
import { cityNameOf } from '@/constants/regions'
import {
  ACTIVITY_TYPES,
  AUTH_LEVEL,
  DEMAND_STATUS,
  DEMAND_STATUS_COLOR,
  FEE_MODE,
  label as enumLabel
} from '@/constants/enums'

const router = useRouter()
const userStore = useUserStore()

const types = ACTIVITY_TYPES
const TYPE_META = {
  运动: { icon: 'fire-o', background: '#fff0e8', color: '#f4511e' },
  学习: { icon: 'notes-o', background: '#eef4ff', color: '#2f6fed' },
  餐饮: { icon: 'shop-o', background: '#fff7e6', color: '#b76e00' },
  出行: { icon: 'logistics', background: '#ecfdf3', color: '#0f9f6e' },
  拼单: { icon: 'friends-o', background: '#f5efff', color: '#7a4bcf' }
}
const cityCode = ref('')
const cityPicker = ref(false)
const activityType = ref('')
const listRef = ref(null)
const marketListRef = ref(null)

// 二手单独占用一个"分类"位：它不属于活动类型，但必须和运动/学习这些同级出现
const MARKET_TYPE = '二手'
const isMarket = computed(() => activityType.value === MARKET_TYPE)

const levelText = computed(() => enumLabel(AUTH_LEVEL, userStore.authLevel))
const cityLabel = computed(() => cityNameOf(cityCode.value))

function onSelectCity({ code }) {
  cityCode.value = code
  listRef.value?.refresh()
  marketListRef.value?.refresh()
}

function fetchMarketPage({ cursor, size }) {
  return listSecondhandItems({ cursor, size, cityCode: cityCode.value || undefined })
}

function toggleMarket() {
  activityType.value = isMarket.value ? '' : MARKET_TYPE
  if (isMarket.value) {
    marketListRef.value?.refresh()
  } else {
    listRef.value?.refresh()
  }
}

function isMine(item) {
  return String(item.publisherId || '') && String(item.publisherId) === String(userStore.userId || '')
}

function fetchPage({ cursor, size }) {
  return pageDemands({
    cursor,
    size,
    cityCode: cityCode.value || undefined,
    activityType: activityType.value || undefined
  })
}

function toggleType(type) {
  // 从"二手"切回活动类型时，需求列表才有意义
  activityType.value = activityType.value === type ? '' : type
  listRef.value?.refresh()
}

function clearType() {
  activityType.value = ''
  listRef.value?.refresh()
}

function statusText(status) {
  return enumLabel(DEMAND_STATUS, Number(status), '—')
}

function statusColor(status) {
  return DEMAND_STATUS_COLOR[Number(status)] || '#86909c'
}

function feeText(feeMode) {
  return enumLabel(FEE_MODE, Number(feeMode), '—')
}

function typeMeta(type) {
  return TYPE_META[type] || { icon: 'apps-o', background: '#f2f3f5', color: '#86909c' }
}

function formatTime(value) {
  return value ? String(value).replace('T', ' ').slice(5, 16) : '待定'
}

function onPublish() {
  if (userStore.authLevel < 2) {
    showToast('发布需求需要 L2 实名认证')
    router.push({ name: 'authCenter', query: { from: '/publish' } })
    return
  }
  router.push('/publish')
}
</script>

<style scoped>
.plaza {
  background:
    radial-gradient(90% 32% at 100% 0%, rgba(255, 122, 69, 0.1), transparent 60%),
    linear-gradient(180deg, #fbfbfc 0%, #f6f7f9 34%, #f6f7f9 100%);
}

.plaza__nav-right {
  display: inline-flex;
  align-items: center;
  gap: 7px;
}

.plaza__feed {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  padding: 4px 9px;
  border-radius: 999px;
  background: #fff;
  border: 1px solid rgba(31, 35, 41, 0.06);
  font-size: 11px;
  color: #626a75;
  line-height: 1;
}

.plaza__feed .van-icon {
  font-size: 12px;
  color: var(--mida-primary);
}

.plaza__auth {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  padding: 4px 9px;
  border-radius: 999px;
  background: #fff1e9;
  font-size: 11px;
  color: var(--mida-primary-deep);
  line-height: 1;
}

.plaza__auth .van-icon {
  font-size: 12px;
}

.plaza__filters {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 14px 20px 0;
}

.plaza__city {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  height: 38px;
  padding: 0 12px;
  background: #fff;
  border: 1px solid rgba(31, 35, 41, 0.06);
  border-radius: 12px;
  box-shadow: 0 3px 10px rgba(31, 35, 41, 0.04);
  font-size: 13px;
  font-weight: 500;
  color: var(--mida-text);
}

.plaza__city > .van-icon {
  color: var(--mida-primary);
  font-size: 15px;
}

.plaza__caret {
  color: var(--mida-text-weak) !important;
  font-size: 11px !important;
}

.plaza__refresh {
  margin-left: auto;
  display: inline-flex;
  align-items: center;
  gap: 4px;
  height: 38px;
  padding: 0 13px;
  border: 1px solid rgba(255, 122, 69, 0.2);
  border-radius: 12px;
  background: #fff;
  color: var(--mida-primary-deep);
  font-size: 12px;
  font-family: inherit;
  cursor: pointer;
}

.plaza__refresh .van-icon {
  font-size: 14px;
}

.plaza__market {
  position: relative;
  overflow: hidden;
  display: flex;
  align-items: center;
  gap: 12px;
  margin: 14px 20px 0;
  padding: 14px 16px;
  border-radius: 16px;
  background: linear-gradient(118deg, #fff8f1 0%, #ffe9d9 56%, #ffddc7 100%);
  border: 1px solid rgba(255, 122, 69, 0.1);
  box-shadow: 0 8px 22px rgba(244, 81, 30, 0.08);
  color: #8f431b;
  cursor: pointer;
}

.plaza__market::before,
.plaza__market::after {
  content: '';
  position: absolute;
  border-radius: 50%;
  background: rgba(255, 122, 69, 0.15);
  pointer-events: none;
}

.plaza__market::before {
  width: 96px;
  height: 96px;
  right: -18px;
  top: -46px;
}

.plaza__market::after {
  width: 34px;
  height: 34px;
  right: 62px;
  bottom: -18px;
  background: rgba(255, 255, 255, 0.5);
}

.plaza__market-icon {
  position: relative;
  z-index: 1;
  flex: none;
  width: 42px;
  height: 42px;
  border-radius: 13px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #fff;
  color: #ff7a45;
  font-size: 22px;
  box-shadow: 0 4px 12px rgba(244, 81, 30, 0.1);
}

.plaza__market-text {
  position: relative;
  z-index: 1;
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.plaza__market-text strong {
  font-size: 15px;
  letter-spacing: 0.2px;
}

.plaza__market-text span {
  font-size: 12px;
  color: #ad6339;
}

.plaza__market-go {
  position: relative;
  z-index: 1;
  flex: none;
  display: inline-flex;
  align-items: center;
  gap: 2px;
  padding: 5px 10px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.7);
  font-size: 12px;
  color: #a04d20;
}

.plaza__market-tags {
  display: none;
}

@media (min-width: 900px) {
  .plaza__market-tags {
    position: relative;
    z-index: 1;
    display: flex;
    align-items: center;
    gap: 8px;
    margin-left: auto;
    margin-right: 18px;
  }

  .plaza__market-tags span {
    padding: 5px 11px;
    border-radius: 999px;
    background: rgba(255, 255, 255, 0.55);
    font-size: 12px;
    color: #9d5732;
  }
}

.plaza__types {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  padding: 16px 20px 0;
}

.plaza__type {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  height: 33px;
  padding: 0 13px;
  border: 1px solid rgba(31, 35, 41, 0.07);
  border-radius: 999px;
  background: #fff;
  color: #4e5969;
  font-size: 13px;
  font-family: inherit;
  cursor: pointer;
  transition:
    color 0.18s ease,
    background 0.18s ease,
    border-color 0.18s ease,
    box-shadow 0.18s ease,
    transform 0.18s ease;
}

.plaza__type .van-icon {
  font-size: 14px;
}

.plaza__type:hover {
  border-color: rgba(255, 122, 69, 0.26);
  color: var(--mida-primary-deep);
  transform: translateY(-1px);
}

.plaza__type--active {
  border-color: transparent;
  background: linear-gradient(135deg, #ff8a5c, #f4511e);
  color: #fff;
  box-shadow: 0 6px 16px rgba(244, 81, 30, 0.24);
}

.plaza__type--active:hover {
  color: #fff;
  border-color: transparent;
}

.plaza__section-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  padding: 22px 20px 0;
}

.plaza__section-title {
  position: relative;
  padding-left: 10px;
  font-size: 16px;
  font-weight: 600;
  letter-spacing: 0.2px;
}

.plaza__section-title::before {
  content: '';
  position: absolute;
  left: 0;
  top: 50%;
  width: 3px;
  height: 15px;
  border-radius: 3px;
  background: linear-gradient(180deg, #ff9a6c, #f4511e);
  transform: translateY(-50%);
}

.plaza__section-note {
  font-size: 11px;
  color: var(--mida-text-weak);
}

.plaza__list {
  padding: 10px 20px 100px;
}

.plaza__list :deep(.van-list__finished-text) {
  padding: 10px 0 4px;
  color: #aeb4bd;
  font-size: 11px;
  letter-spacing: 0.4px;
}

.demand-card {
  position: relative;
  display: flex;
  flex-direction: column;
  height: 100%;
  padding: 16px 18px 14px;
  border-radius: 16px;
  border: 1px solid rgba(255, 122, 69, 0.08);
  box-shadow: 0 6px 20px rgba(31, 35, 41, 0.05);
  transition:
    box-shadow 0.2s ease,
    transform 0.2s ease,
    border-color 0.2s ease;
  cursor: pointer;
}

.demand-card:hover {
  transform: translateY(-2px);
  border-color: rgba(255, 122, 69, 0.2);
  box-shadow: 0 12px 28px rgba(31, 35, 41, 0.1);
}

.demand-card__head {
  display: flex;
  align-items: flex-start;
  gap: 12px;
}

.demand-card__icon {
  flex: none;
  width: 42px;
  height: 42px;
  border-radius: 13px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 21px;
}

.demand-card__title {
  flex: 1;
  min-width: 0;
  padding-top: 1px;
  font-size: 16px;
  font-weight: 600;
  line-height: 1.42;
  letter-spacing: 0.1px;
  word-break: break-all;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.demand-card__tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 9px;
}

.demand-card__tags :deep(.van-tag) {
  padding: 2px 9px;
  border-radius: 999px;
  font-size: 11px;
  line-height: 18px;
}

.demand-card__meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px 12px;
  margin-top: 11px;
  font-size: 12.5px;
  color: #4e5969;
}

.demand-card__meta span:first-child {
  color: #303540;
  font-weight: 500;
}

.demand-card__place {
  display: flex;
  align-items: center;
  gap: 4px;
  margin-top: 7px;
  font-size: 12.5px;
  color: #4e5969;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.demand-card__place .van-icon {
  flex: none;
  color: #a9afb8;
  font-size: 14px;
}

.demand-card__foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-top: auto;
  padding-top: 11px;
  border-top: 1px solid #f1f2f4;
}

.demand-card__facts {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: 12px;
  color: var(--mida-text-weak);
}

.demand-card__facts span {
  display: inline-flex;
  align-items: center;
  gap: 3px;
}

.demand-card__facts .van-icon {
  font-size: 13px;
  color: #a9afb8;
}

.demand-card__fee {
  padding: 2px 8px;
  border-radius: 999px;
  background: #f7f8fa;
  color: #626a75;
}

.demand-card__arrow {
  color: #c2c7ce;
  font-size: 15px;
}

.plaza__fab {
  position: fixed;
  right: max(20px, calc((100vw - var(--mida-shell-width)) / 2 + 20px));
  bottom: calc(78px + env(safe-area-inset-bottom));
  z-index: 18;
}

.plaza__fab .van-button {
  height: 44px;
  padding: 0 20px;
  border: none;
  font-size: 14px;
  font-weight: 500;
  letter-spacing: 0.3px;
  box-shadow: 0 10px 24px rgba(244, 81, 30, 0.3);
}

@media (min-width: 900px) {
  .plaza__filters,
  .plaza__types,
  .plaza__section-head {
    padding-left: 32px;
    padding-right: 32px;
  }

  .plaza__market {
    margin-left: 32px;
    margin-right: 32px;
  }

  .plaza__list {
    padding: 12px 32px 110px;
  }

  .plaza__list :deep(.cursor-list__items--grid) {
    gap: 16px;
  }

  .plaza__fab {
    right: max(32px, calc((100vw - var(--mida-shell-width)) / 2 + 32px));
  }
}

@media (max-width: 420px) {
  .plaza__filters,
  .plaza__types,
  .plaza__section-head {
    padding-left: 14px;
    padding-right: 14px;
  }

  .plaza__market {
    margin-left: 14px;
    margin-right: 14px;
  }

  .plaza__list {
    padding-left: 14px;
    padding-right: 14px;
  }

  .plaza__fab {
    right: 14px;
  }
}
.plaza__more {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 4px;
  margin-top: 12px;
  padding: 10px;
  font-size: 13px;
  color: var(--mida-primary-deep);
}

.goods-card {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 10px;
}

.goods-card__cover {
  width: 100%;
  aspect-ratio: 1 / 1;
  border-radius: 10px;
  overflow: hidden;
  background: #f5f6f8;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #c8ccd4;
  font-size: 26px;
}

.goods-card__cover img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.goods-card__title {
  font-size: 13px;
  font-weight: 600;
  line-height: 1.4;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.goods-card__foot {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 6px;
}

.goods-card__price {
  font-size: 15px;
  font-weight: 700;
  color: var(--mida-primary-deep);
}
</style>
