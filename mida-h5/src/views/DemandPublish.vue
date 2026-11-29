<template>
  <div class="page publish">
    <van-nav-bar title="发布需求" left-arrow fixed placeholder @click-left="router.back()" />

    <div class="section">
      <div class="card">
        <van-field v-model="form.title" label="标题" maxlength="60" placeholder="例如：周六下午川大打球 3 缺 2" />
        <van-field v-model="cityLabel" label="城市" readonly is-link placeholder="选择城市" @click="cityPicker = true" />

        <div class="publish__row">
          <div class="publish__label">活动类型</div>
          <div class="publish__chips">
            <van-tag
              v-for="type in types"
              :key="type"
              :type="form.activityType === type ? 'primary' : 'default'"
              size="medium"
              class="publish__chip"
              @click="form.activityType = type"
            >
              {{ type }}
            </van-tag>
          </div>
        </div>

        <van-field
          v-model="form.startTime"
          label="开始时间"
          type="datetime-local"
          placeholder="至少晚于当前 10 分钟"
        />
        <van-field v-model="form.endTime" label="结束时间" type="datetime-local" placeholder="可不填" />
        <van-field v-model="form.locationName" label="活动地点" maxlength="120" placeholder="具体到场馆/门店" />
        <van-field
          v-model="form.description"
          label="详细说明"
          type="textarea"
          rows="3"
          maxlength="1000"
          show-word-limit
          placeholder="集合方式、费用、注意事项"
        />
      </div>
    </div>

    <div class="section">
      <div class="card">
        <div class="publish__row">
          <div class="publish__label">需要人数（含自己）</div>
          <van-stepper v-model="form.needCount" :min="2" :max="20" integer />
        </div>
        <div class="publish__row">
          <div class="publish__label">报名者最低等级</div>
          <van-stepper v-model="form.authLimit" :min="1" :max="4" integer />
        </div>
        <div class="publish__row publish__row--block">
          <div class="publish__label">性别限制</div>
          <van-radio-group v-model="form.genderLimit" direction="horizontal">
            <van-radio :name="0">不限</van-radio>
            <van-radio :name="1">仅男生</van-radio>
            <van-radio :name="2">仅女生</van-radio>
          </van-radio-group>
        </div>
        <div class="publish__row publish__row--block">
          <div class="publish__label">费用方式</div>
          <van-radio-group v-model="form.feeMode" direction="horizontal">
            <van-radio :name="0">免费</van-radio>
            <van-radio :name="1">AA 均摊</van-radio>
            <van-radio :name="2">我承担</van-radio>
          </van-radio-group>
        </div>
      </div>
    </div>

    <div class="bottom-bar">
      <van-button type="primary" block round :loading="submitting" @click="onSubmit">提交审核</van-button>
      <p class="muted publish__tip">发布后统一进入人工审核，审核期间仅自己可见；通过后展示在广场。</p>
    </div>

    <CityPicker v-model:show="cityPicker" :value="form.cityCode" @select="onSelectCity" />
  </div>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showSuccessToast, showToast } from 'vant'
import CityPicker from '@/components/CityPicker.vue'
import { createDemand } from '@/api/demand'
import { ACTIVITY_TYPES } from '@/constants/enums'
import { cityNameOf } from '@/constants/cities'

const router = useRouter()
const types = ACTIVITY_TYPES
const submitting = ref(false)
const cityPicker = ref(false)
const cityLabel = computed({
  get: () => (form.cityCode ? cityNameOf(form.cityCode) : ''),
  set: () => {}
})

const form = reactive({
  title: '',
  activityType: '',
  startTime: '',
  endTime: '',
  locationName: '',
  description: '',
  cityCode: '',
  needCount: 2,
  genderLimit: 0,
  authLimit: 1,
  feeMode: 0
})

function toServerTime(value) {
  if (!value) return undefined
  const normalized = value.length === 16 ? `${value}:00` : value
  return normalized.replace('T', ' ')
}

function validate() {
  if (!form.title.trim()) return '请填写标题'
  if (!form.activityType) return '请选择活动类型'
  if (!form.startTime) return '请选择开始时间'
  const start = new Date(toServerTime(form.startTime).replace(' ', 'T'))
  if (Number.isNaN(start.getTime()) || start.getTime() < Date.now() + 10 * 60 * 1000) {
    return '开始时间需晚于当前 10 分钟以上'
  }
  if (!form.locationName.trim()) return '请填写活动地点'
  if (!/^\d{6}$/.test(form.cityCode)) return '请选择城市'
  if (form.needCount < 2 || form.needCount > 20) return '需要人数需在 2-20 之间'
  return ''
}

function onSelectCity({ code }) {
  form.cityCode = code
}

async function onSubmit() {
  const message = validate()
  if (message) {
    showToast(message)
    return
  }
  submitting.value = true
  try {
    const data = await createDemand({
      title: form.title.trim(),
      activityType: form.activityType,
      startTime: toServerTime(form.startTime),
      endTime: toServerTime(form.endTime),
      locationName: form.locationName.trim(),
      description: form.description.trim() || undefined,
      cityCode: form.cityCode,
      needCount: Number(form.needCount),
      genderLimit: Number(form.genderLimit),
      authLimit: Number(form.authLimit),
      feeMode: Number(form.feeMode)
    })
    showSuccessToast(data?.status === 1 ? '已提交，审核中' : '发布成功')
    router.replace(`/demand/${data.demandId}`)
  } catch (e) {
    showToast(e.message)
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.publish__row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 16px;
  font-size: 14px;
}

.publish__row--block {
  flex-direction: column;
  align-items: flex-start;
}

.publish__label {
  color: #1f2329;
  flex: 0 0 auto;
}

.publish__chips {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.publish__chip {
  padding: 4px 10px;
}

.publish__tip {
  margin: 8px 0 0;
  line-height: 1.6;
}
</style>
