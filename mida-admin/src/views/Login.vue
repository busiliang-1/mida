<template>
  <div class="bridge">
    <div class="bridge__card">
      <div class="bridge__mark">搭</div>
      <div class="bridge__title">正在前往登录页</div>
      <div class="bridge__desc">用户端和管理端共用一个登录界面，登录成功后会回到管理后台。</div>
      <el-button class="bridge__btn" type="primary" @click="go">手动前往</el-button>
    </div>
  </div>
</template>

<script setup>
import { onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getToken } from '@/utils/auth'
import { goUserLogin } from '@/utils/entry'

const route = useRoute()
const router = useRouter()

function target() {
  const raw = typeof route.query.redirect === 'string' ? route.query.redirect : ''
  return raw.startsWith('/') ? raw : '/dashboard'
}

function go() {
  goUserLogin(target())
}

onMounted(() => {
  // 已经登录过就别绕一圈了
  if (getToken()) {
    router.replace(target())
    return
  }
  go()
})
</script>

<style scoped>
.bridge {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
  background: linear-gradient(165deg, #fff6f0 0%, #f7f8fb 48%, #eef1f6 100%);
}

.bridge__card {
  width: 360px;
  max-width: 100%;
  padding: 32px 28px 28px;
  border-radius: 20px;
  border: 1px solid rgba(255, 255, 255, 0.9);
  background: #fff;
  box-shadow: 0 2px 6px rgba(31, 41, 55, 0.04), 0 22px 54px rgba(31, 41, 55, 0.1);
}

.bridge__mark {
  width: 44px;
  height: 44px;
  border-radius: 14px;
  background: linear-gradient(135deg, #ff9558, #ff5a2c);
  box-shadow: 0 8px 18px rgba(255, 100, 45, 0.28);
  color: #fff;
  font-size: 20px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 18px;
}

.bridge__title {
  font-size: 19px;
  font-weight: 700;
  color: #111827;
}

.bridge__desc {
  margin: 8px 0 20px;
  font-size: 13px;
  line-height: 1.6;
  color: #6b7280;
}

.bridge__btn {
  width: 100%;
  height: 42px;
  border: none;
  border-radius: 11px;
  background: linear-gradient(135deg, #ff9558, #ff5a2c);
}
</style>
