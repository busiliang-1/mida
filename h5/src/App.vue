<template>
  <router-view />
  <!-- 底栏按前端甲 main 分支统一：只在标记 meta.tab 的 5 个一级页显示，
       详情/表单页自动隐藏，高亮交给 van-tabbar 的 route 模式。 -->
  <TabBar v-if="showTab" />
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import TabBar from '@/components/TabBar.vue'

const route = useRoute()
const showTab = computed(() => route.meta.tab === true)
</script>
