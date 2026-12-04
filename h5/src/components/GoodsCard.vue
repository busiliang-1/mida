<template>
  <div class="goods-card mida-card" @click="$emit('open', item.goodsId)">
    <div class="goods-card__media">
      <van-image
        v-if="item.cover"
        :src="item.cover"
        fit="cover"
        radius="8 8 0 0"
        class="goods-card__cover"
        lazy-load
      />
      <div v-else class="goods-card__placeholder">
        <van-icon name="photo-o" size="28" />
        <span>暂无实拍图</span>
      </div>
      <span v-if="statusText" class="goods-card__badge">{{ statusText }}</span>
    </div>
    <div class="goods-card__body">
      <div class="goods-card__title">{{ item.title }}</div>
      <div class="goods-card__bottom">
        <span class="goods-card__price">¥{{ item.price }}</span>
        <van-tag plain type="primary">{{ item.category || '其他' }}</van-tag>
      </div>
      <div v-if="item.sellerName" class="goods-card__seller">
        <span class="goods-card__avatar">{{ item.sellerName.slice(0, 1) }}</span>
        <span class="goods-card__seller-name">{{ item.sellerName }}</span>
        <van-tag v-if="item.sellerAuthLevel && item.sellerAuthLevel >= 3" type="primary" plain>
          L3
        </van-tag>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { GoodsItem } from '@/api/types'

const props = defineProps<{ item: GoodsItem }>()
defineEmits<{ open: [goodsId: string] }>()

const statusText = computed(() => {
  const map: Record<number, string> = { 1: '已锁定', 2: '已售', 3: '已下架' }
  return map[props.item.status] || ''
})
</script>

<style scoped>
.goods-card {
  overflow: hidden;
  cursor: pointer;
}
.goods-card__media {
  position: relative;
  height: 140px;
}
.goods-card__cover {
  width: 100%;
  height: 140px;
  display: block;
}
.goods-card__placeholder {
  width: 100%;
  height: 140px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  background: linear-gradient(135deg, #fff1e8, #ffe0cd);
  color: var(--mida-primary);
  font-size: 12px;
}
.goods-card__badge {
  position: absolute;
  top: 8px;
  right: 8px;
  padding: 2px 8px;
  border-radius: 10px;
  background: rgba(0, 0, 0, 0.55);
  color: #fff;
  font-size: 11px;
}
.goods-card__body {
  padding: 8px 10px 10px;
}
.goods-card__title {
  font-size: 14px;
  line-height: 1.4;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  margin-bottom: 8px;
}
.goods-card__bottom {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.goods-card__price {
  color: var(--mida-primary);
  font-size: 16px;
  font-weight: 600;
}
.goods-card__seller {
  display: flex;
  align-items: center;
  gap: 5px;
  margin-top: 8px;
  padding-top: 8px;
  border-top: 1px solid #f5f5f5;
  font-size: 11px;
  color: var(--mida-text-secondary);
}
.goods-card__avatar {
  width: 18px;
  height: 18px;
  border-radius: 50%;
  background: var(--mida-primary-light);
  color: var(--mida-primary);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-weight: 600;
}
.goods-card__seller-name {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
