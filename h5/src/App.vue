<template>
  <router-view />
  <!-- 内容页临时底栏（4 tab）：前端甲接入 6 tab 全局底栏后替换本组件 -->
  <TabBar v-if="showTab" :active="activeTab" />
</template>

<script setup lang="ts">
// 根组件：路由出口 + 内容页底栏。
// 只在「一级 tab 页」显示：/feed /goods /member /user/me；详情/表单页（meta.tab 未置 true）隐藏。
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import TabBar from '@/components/TabBar.vue'

const route = useRoute()

const TAB_PATHS = ['/feed', '/goods', '/member', '/user/me']

const showTab = computed(
  () => route.meta.tab === true || TAB_PATHS.includes(route.path),
)

const activeTab = computed(() => {
  const p = route.path
  if (p.startsWith('/goods')) return 'goods'
  if (p.startsWith('/member')) return 'member'
  if (p.startsWith('/user')) return 'home'
  return 'feed'
})
</script>
