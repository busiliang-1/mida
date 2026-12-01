<template>
  <van-popup
    :show="show"
    position="bottom"
    round
    @update:show="(value) => emit('update:show', value)"
  >
    <div class="city-picker">
      <div class="city-picker__head">
        <span class="city-picker__title">选择城市</span>
        <button type="button" class="city-picker__all" @click="pickAll">不限城市</button>
      </div>
      <p class="muted city-picker__tip">
        先选省份再选城市；发布需求与闲置需精确到市，附近的人按省展示。
      </p>
      <van-picker
        :columns="columns"
        :model-value="modelValue"
        cancel-button-text="取消"
        confirm-button-text="确定"
        :show-toolbar="true"
        @change="onChange"
        @cancel="emit('update:show', false)"
        @confirm="onConfirm"
      />
    </div>
  </van-popup>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { PROVINCES, findCity } from '@/constants/regions'

const props = defineProps({
  show: { type: Boolean, default: false },
  value: { type: String, default: '' }
})
const emit = defineEmits(['update:show', 'select'])

const DEFAULT_PROVINCE = '510000' // 四川省：项目首发地区，没有历史选择时默认落在这里

const provinceCode = ref(DEFAULT_PROVINCE)
const cityCode = ref('')

const columns = computed(() => {
  const province = PROVINCES.find((item) => item.code === provinceCode.value) || PROVINCES[0]
  return [
    PROVINCES.map((item) => ({ text: item.name, value: item.code })),
    province.cities.map((item) => ({ text: item.name, value: item.code }))
  ]
})

const modelValue = computed(() => [provinceCode.value, cityCode.value])

// 打开时按当前值回显：比如已选"西昌市"，要自动定位到四川省 + 西昌市
watch(
  () => props.show,
  (visible) => {
    if (!visible) return
    const city = findCity(props.value)
    if (city) {
      provinceCode.value = city.provinceCode
      cityCode.value = city.code
      return
    }
    provinceCode.value = DEFAULT_PROVINCE
    cityCode.value = PROVINCES.find((p) => p.code === DEFAULT_PROVINCE)?.cities?.[0]?.code || ''
  }
)

/** 换省要立即把市列切到该省，否则会出现"四川省 + 杭州市"这种错配 */
function onChange({ selectedOptions }) {
  const pickedProvince = selectedOptions?.[0]
  if (pickedProvince && pickedProvince.value !== provinceCode.value) {
    provinceCode.value = pickedProvince.value
    const province = PROVINCES.find((item) => item.code === pickedProvince.value)
    cityCode.value = province?.cities?.[0]?.code || ''
    return
  }
  const pickedCity = selectedOptions?.[1]
  if (pickedCity) {
    cityCode.value = pickedCity.value
  }
}

function onConfirm({ selectedOptions }) {
  const city = selectedOptions?.[1]
  if (!city) {
    return
  }
  emit('select', { code: city.value, name: city.text, provinceCode: provinceCode.value })
  emit('update:show', false)
}

function pickAll() {
  emit('select', { code: '', name: '全部城市', provinceCode: '' })
  emit('update:show', false)
}
</script>

<style scoped>
.city-picker {
  padding-bottom: env(safe-area-inset-bottom);
}

.city-picker__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 16px 0;
}

.city-picker__title {
  font-size: 16px;
  font-weight: 600;
}

.city-picker__all {
  border: none;
  background: none;
  font-size: 13px;
  color: var(--mida-primary-deep);
}

.city-picker__tip {
  margin: 6px 16px 4px;
  font-size: 12px;
  line-height: 1.6;
}
</style>
