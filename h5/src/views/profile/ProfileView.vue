<template>
  <div class="page">
    <van-nav-bar title="我的" fixed placeholder>
      <template #right>
        <van-icon
          v-if="showBridgeCheck"
          name="setting-o"
          size="18"
          @click="$router.push('/bridge-check')"
        />
      </template>
    </van-nav-bar>

    <div class="profile-hero" @click="$router.push('/user/me')">
      <div class="profile-hero__avatar">{{ initial }}</div>
      <div class="profile-hero__info">
        <strong>{{ nickname }}</strong>
        <span>{{ levelText }}</span>
      </div>
      <van-icon name="arrow" class="profile-hero__arrow" />
    </div>

    <van-cell-group inset class="profile-cells">
      <van-cell title="我的主页" value="动态、闲置、签名" icon="user-o" is-link to="/user/me" />
      <van-cell title="搭子动态" value="同城信息流" icon="notes-o" is-link to="/feed" />
      <van-cell title="二手市场" value="逛闲置 · 挂售" icon="shop-o" is-link to="/market" />
      <van-cell title="我的二手订单" icon="orders-o" is-link to="/goods/orders" />
      <van-cell title="会员中心" icon="gem-o" is-link to="/member" />
    </van-cell-group>

    <div class="profile-tip">更多功能（钱包、认证、信用、消息）待前端甲集成后开放</div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted } from 'vue'
import { useUserStore } from '@/stores/user'

const userStore = useUserStore()
const showBridgeCheck = import.meta.env.DEV || import.meta.env.MODE === 'test'

onMounted(() => {
  void userStore.ensureProfile()
})

const nickname = computed(() => userStore.profile?.nickname || '未登录')
const initial = computed(() => nickname.value.slice(0, 1))
const levelText = computed(() => {
  const level = Number(userStore.profile?.authLevel || 1)
  return ({ 1: 'L1 未认证', 2: 'L2 已实名', 3: 'L3 学生认证' } as Record<number, string>)[level] || 'L1 未认证'
})
</script>

<style scoped>
.profile-hero {
  display: flex;
  align-items: center;
  gap: 12px;
  margin: 12px 16px;
  padding: 18px;
  border-radius: 14px;
  background: linear-gradient(135deg, #ff9a6c, #f4511e);
  color: #fff;
  cursor: pointer;
}
.profile-hero__avatar {
  width: 52px;
  height: 52px;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.22);
  display: grid;
  place-items: center;
  font-size: 22px;
  font-weight: 600;
  flex-shrink: 0;
}
.profile-hero__info {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.profile-hero__info strong {
  font-size: 17px;
}
.profile-hero__info span {
  font-size: 12px;
  opacity: 0.9;
}
.profile-hero__arrow {
  opacity: 0.8;
}
.profile-cells {
  margin-top: 4px;
}
.profile-tip {
  margin: 18px 16px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--mida-text-secondary);
  text-align: center;
}
</style>
