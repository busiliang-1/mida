<template>
  <div class="user-avatar" :class="{ 'user-avatar--round': round }" :style="rootStyle">
    <van-image
      v-if="showImage"
      :src="src"
      fit="cover"
      width="100%"
      height="100%"
      @error="failed = true"
    />
    <van-icon v-else-if="icon" :name="icon" />
    <span v-else>{{ initial }}</span>
  </div>
</template>

<script setup>
import { computed, ref, watch } from 'vue'

const props = defineProps({
  src: { type: String, default: '' },
  name: { type: String, default: '觅' },
  size: { type: Number, default: 44 },
  round: { type: Boolean, default: true },
  icon: { type: String, default: '' }
})

const failed = ref(false)

watch(
  () => props.src,
  () => {
    failed.value = false
  }
)

const showImage = computed(() => Boolean(props.src) && !failed.value)
const initial = computed(() => {
  const raw = (props.name || '觅').trim().slice(0, 1) || '觅'
  // 拉丁字母统一大写：小写 x 看着像关闭按钮
  return /[a-z]/.test(raw) ? raw.toUpperCase() : raw
})

const palette = [
  ['#fff0e8', '#f4511e'],
  ['#eef4ff', '#2f6fed'],
  ['#ecfdf3', '#0f9f6e'],
  ['#fff7e6', '#b76e00'],
  ['#f5efff', '#7a4bcf'],
  ['#eaf7fb', '#0b7f9c']
]

const tone = computed(() => {
  const text = props.name || '觅'
  let code = 0
  for (let i = 0; i < text.length; i += 1) code += text.charCodeAt(i)
  return palette[code % palette.length]
})

const rootStyle = computed(() => ({
  width: `${props.size}px`,
  height: `${props.size}px`,
  background: tone.value[0],
  color: tone.value[1],
  fontSize: `${Math.round(props.size * 0.38)}px`
}))
</script>

<style scoped>
.user-avatar {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex: none;
  overflow: hidden;
  font-weight: 700;
  line-height: 1;
  user-select: none;
}

.user-avatar--round {
  border-radius: 50%;
}

.user-avatar :deep(.van-image) {
  display: block;
  width: 100%;
  height: 100%;
}
</style>
