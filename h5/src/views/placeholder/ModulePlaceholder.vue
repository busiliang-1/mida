<template>
  <div class="page">
    <van-nav-bar :title="title" fixed placeholder />

    <div class="placeholder">
      <div class="placeholder__icon"><van-icon name="underway-o" size="40" /></div>
      <div class="placeholder__title">{{ title }}模块接入中</div>
      <div class="placeholder__desc">{{ description }}</div>
      <van-button type="primary" plain round size="small" @click="router.push('/plaza')">
        返回广场
      </van-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'

const route = useRoute()
const router = useRouter()

const title = computed(() => String(route.meta.title || '该模块'))
const description = computed(() => String(route.meta.description || '核心页面由前端甲提供，集成后开放。'))
</script>

<style scoped>
.placeholder {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  padding: 80px 32px;
  text-align: center;
}
.placeholder__icon {
  width: 80px;
  height: 80px;
  border-radius: 50%;
  display: grid;
  place-items: center;
  background: var(--mida-primary-light);
  color: var(--mida-primary);
}
.placeholder__title {
  font-size: 16px;
  font-weight: 600;
}
.placeholder__desc {
  font-size: 13px;
  line-height: 1.6;
  color: var(--mida-text-secondary);
}
</style>
