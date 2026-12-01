<template>
  <van-popup
    :show="show"
    position="bottom"
    round
    @update:show="(value) => emit('update:show', value)"
  >
    <van-picker
      title="选择城市"
      :columns="columns"
      :model-value="selectedValues"
      cancel-button-text="取消"
      confirm-button-text="确定"
      @cancel="emit('update:show', false)"
      @confirm="onConfirm"
    />
  </van-popup>
</template>

<script setup>
import { computed } from 'vue'
import { CITIES } from '@/constants/cities'

const props = defineProps({
  show: { type: Boolean, default: false },
  value: { type: String, default: '' }
})
const emit = defineEmits(['update:show', 'select'])

const columns = CITIES.map((item) => ({ text: item.name, value: item.code }))
const selectedValues = computed(() => [props.value || ''])

function onConfirm({ selectedOptions }) {
  const picked = selectedOptions?.[0] || columns[0]
  emit('select', { code: picked.value, name: picked.text })
  emit('update:show', false)
}
</script>
