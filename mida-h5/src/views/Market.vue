<template>
  <div class="page market">
    <van-nav-bar title="二手市场" left-arrow fixed placeholder @click-left="router.back()">
      <template #right>
        <span class="market__mine" @click="router.push('/market/orders?tab=items')">我的二手</span>
      </template>
    </van-nav-bar>

    <div class="section market__search">
      <van-search
        v-model="keyword"
        shape="round"
        placeholder="搜教材、数码、运动装备"
        background="transparent"
        @search="refresh"
        @clear="refresh"
      />
      <div class="market__categories">
        <button
          class="market__chip"
          :class="{ 'market__chip--active': !category }"
          @click="setCategory('')"
        >
          全部
        </button>
        <button
          v-for="item in categories"
          :key="item"
          class="market__chip"
          :class="{ 'market__chip--active': category === item }"
          @click="setCategory(item)"
        >
          {{ item }}
        </button>
      </div>
      <div class="market__sort">
        <span class="muted">同城闲置 · 支持面交</span>
        <div class="market__sort-tags">
          <span :class="{ 'market__sort-active': sort === 'latest' }" @click="setSort('latest')">最新</span>
          <span :class="{ 'market__sort-active': sort === 'price_asc' }" @click="setSort('price_asc')">价格低</span>
          <span :class="{ 'market__sort-active': sort === 'price_desc' }" @click="setSort('price_desc')">价格高</span>
        </div>
      </div>
    </div>

    <div class="section market__list">
      <CursorList
        ref="listRef"
        :fetcher="fetchPage"
        row-key="itemId"
        :columns="2"
        empty-text="没有搜到闲置，换个关键词或分类看看"
      >
        <template #item="{ item }">
          <div class="card market-card" @click="router.push(`/market/${item.itemId}`)">
            <div
              class="market-card__cover"
              :style="{ background: themeOf(item.category).background, color: themeOf(item.category).color }"
            >
              <van-icon :name="themeOf(item.category).icon" class="market-card__icon" />
              <span class="market-card__condition">{{ item.condition }}</span>
              <span class="market-card__views">{{ item.viewCount || 0 }} 浏览</span>
            </div>
            <div class="market-card__title">{{ item.title }}</div>
            <div class="market-card__price">
              <strong>¥{{ item.price }}</strong>
              <span v-if="Number(item.originalPrice)">¥{{ item.originalPrice }}</span>
            </div>
            <div class="market-card__meta">
              <span>{{ item.sellerName }}</span>
              <span>{{ cityText(item.cityCode) }}</span>
            </div>
          </div>
        </template>
      </CursorList>
    </div>

    <div class="market__fab">
      <van-button type="primary" round icon="plus" @click="onPublish">卖闲置</van-button>
    </div>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { showToast } from 'vant'
import CursorList from '@/components/CursorList.vue'
import { listSecondhandItems } from '@/api/secondhand'
import { SECONDHAND_CATEGORIES, categoryTheme } from '@/constants/secondhand'
import { ALL_CITIES } from '@/constants/regions'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const userStore = useUserStore()
const categories = SECONDHAND_CATEGORIES
const category = ref('')
const keyword = ref('')
const sort = ref('latest')
const listRef = ref(null)

function themeOf(value) {
  return categoryTheme(value)
}

function cityText(code) {
  if (!code) return '同城'
  const city = ALL_CITIES.find((item) => item.code === String(code))
  return city ? city.name : '其他城市'
}

function fetchPage({ cursor, size }) {
  return listSecondhandItems({
    cursor,
    size,
    category: category.value || undefined,
    keyword: keyword.value.trim() || undefined,
    sort: sort.value
  })
}

function refresh() {
  listRef.value?.refresh()
}

function setCategory(value) {
  if (!value) {
    category.value = ''
    refresh()
    return
  }
  category.value = category.value === value ? '' : value
  refresh()
}

function setSort(value) {
  sort.value = value
  refresh()
}

function onPublish() {
  if (userStore.authLevel < 2) {
    showToast('发布闲置需要 L2 实名认证')
    router.push({ name: 'authCenter', query: { from: '/market/publish' } })
    return
  }
  router.push('/market/publish')
}
</script>

<style scoped>
.market__mine {
  font-size: 13px;
  color: var(--mida-primary);
}

.market__search {
  padding-bottom: 4px;
}

.market__search :deep(.van-search) {
  padding: 4px 0 8px;
}

.market__categories {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.market__chip {
  border: 0;
  padding: 6px 13px;
  border-radius: 999px;
  background: #fff;
  color: #4e5969;
  font-size: 12px;
  line-height: 1.2;
  font-family: inherit;
  box-shadow: 0 1px 3px rgba(31, 35, 41, 0.05);
}

.market__chip--active {
  background: var(--mida-primary);
  color: #fff;
  box-shadow: 0 6px 14px rgba(255, 106, 53, 0.24);
}

.market__sort {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-top: 10px;
}

.market__sort-tags {
  display: flex;
  gap: 10px;
  font-size: 12px;
  color: var(--mida-text-weak);
}

.market__sort-tags span {
  padding: 4px 8px;
  border-radius: 9px;
}

.market__sort-active {
  color: var(--mida-primary);
  background: var(--mida-primary-soft);
  font-weight: 600;
}

.market__list {
  padding-bottom: 92px;
}

.market-card {
  padding: 8px;
  overflow: hidden;
}

.market-card__cover {
  position: relative;
  height: 108px;
  border-radius: 9px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.market-card__icon {
  font-size: 40px;
  opacity: 0.8;
}

.market-card__condition {
  position: absolute;
  left: 6px;
  top: 6px;
  padding: 1px 6px;
  border-radius: 8px;
  font-size: 10px;
  color: #fff;
  background: rgba(0, 0, 0, 0.26);
}

.market-card__views {
  position: absolute;
  right: 6px;
  bottom: 6px;
  font-size: 10px;
  color: rgba(0, 0, 0, 0.45);
}

.market-card__title {
  margin-top: 8px;
  font-size: 13px;
  font-weight: 600;
  line-height: 1.45;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.market-card__price {
  display: flex;
  align-items: baseline;
  gap: 6px;
  margin-top: 5px;
}

.market-card__price strong {
  color: #e8590c;
  font-size: 17px;
}

.market-card__price span {
  color: var(--mida-text-weak);
  font-size: 10px;
  text-decoration: line-through;
}

.market-card__meta {
  display: flex;
  justify-content: space-between;
  gap: 4px;
  margin-top: 5px;
  font-size: 10px;
  color: var(--mida-text-weak);
}

.market__fab {
  position: fixed;
  right: 16px;
  bottom: 24px;
  z-index: 5;
}
</style>
