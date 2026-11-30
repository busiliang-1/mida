<template>
  <div class="goods-card mida-card" @click="$emit('open', item.goodsId)">
    <van-image :src="item.cover" fit="cover" radius="8" class="goods-card__cover" lazy-load />
    <div class="goods-card__body">
      <div class="goods-card__title">{{ item.title }}</div>
      <div class="goods-card__bottom">
        <span class="goods-card__price">¥{{ item.price }}</span>
        <van-tag plain type="primary">{{ item.category }}</van-tag>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import type { GoodsItem } from '@/api/types'

defineProps<{ item: GoodsItem }>()
defineEmits<{ open: [goodsId: string] }>()
</script>

<style scoped>
.goods-card {
  overflow: hidden;
  cursor: pointer;
}
.goods-card__cover {
  width: 100%;
  height: 140px;
  display: block;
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
</style>
