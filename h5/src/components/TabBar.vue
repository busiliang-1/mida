<template>
    <van-tabbar :model-value="active" @change="onChange" fixed>
    <van-tabbar-item v-for="t in tabs" :key="t.to" :name="t.name" :icon="t.icon">
      {{ t.label }}
    </van-tabbar-item>
  </van-tabbar>
</template>

<script setup lang="ts">
import { useRouter } from 'vue-router'

// 底部导航（内容页子集，供前端乙页面内跳转；核心页 Tab 由前端甲接入后合并）
// 页面容器 .page 已预留 64px 底部内边距，故此处不再使用 placeholder 占位。
defineProps<{ active: string }>()
const router = useRouter()

const tabs = [
  { name: 'feed', label: '动态', icon: 'newspaper-o', to: '/feed' },
  { name: 'goods', label: '二手', icon: 'shop-o', to: '/goods' },
  { name: 'member', label: '会员', icon: 'diamond-o', to: '/member' },
  { name: 'home', label: '主页', icon: 'user-o', to: '/user/me' },
]

function onChange(name: string | number) {
  const t = tabs.find((x) => x.name === name)
  if (t) router.push(t.to)
}
</script>
