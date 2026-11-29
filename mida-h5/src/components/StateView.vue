<template>
  <div class="state-view">
    <div v-if="loading" class="state-view__box">
      <van-loading size="22" vertical>加载中</van-loading>
    </div>
    <div v-else-if="error" class="state-view__box">
      <van-empty image="error" :description="errorText" />
      <van-button size="small" plain type="primary" @click="$emit('retry')">重试</van-button>
    </div>
    <div v-else-if="empty" class="state-view__box">
      <van-empty :description="emptyText">
        <template #default>
          <slot name="empty" />
        </template>
      </van-empty>
    </div>
    <slot v-else />
  </div>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  loading: { type: Boolean, default: false },
  error: { type: Object, default: null },
  empty: { type: Boolean, default: false },
  emptyText: { type: String, default: '暂无数据' }
})

defineEmits(['retry'])

const errorText = computed(() => props.error?.message || '请求失败')
</script>

<style scoped>
.state-view__box {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  padding: 24px 0;
}
</style>
