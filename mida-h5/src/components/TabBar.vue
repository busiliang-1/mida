<template>
  <van-tabbar route fixed placeholder safe-area-inset-bottom active-color="#ff7a45" inactive-color="#86909c">
    <van-tabbar-item replace to="/plaza" icon="wap-home-o">广场</van-tabbar-item>
    <van-tabbar-item replace to="/social" icon="friends-o">交友</van-tabbar-item>
    <van-tabbar-item replace to="/market" icon="shop-o">二手</van-tabbar-item>
    <van-tabbar-item replace to="/sessions" icon="chat-o" :badge="badge">消息</van-tabbar-item>
    <van-tabbar-item replace to="/profile" icon="user-o">我的</van-tabbar-item>
  </van-tabbar>
</template>

<script setup>
import { computed } from 'vue'
import { useMessageStore } from '@/stores/messages'

const messageStore = useMessageStore()
const badge = computed(() => {
  const count = messageStore.unread
  if (!count) return ''
  return count > 99 ? '99+' : String(count)
})
</script>
