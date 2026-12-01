<template>
  <div class="page market-publish">
    <van-nav-bar title="发布闲置" left-arrow fixed placeholder @click-left="router.back()" />

    <div class="section">
      <div class="card">
        <van-field v-model="form.title" label="标题" maxlength="50" placeholder="例如：九成新山地自行车，送车锁" />
        <van-field v-model="form.price" label="售价" type="number" placeholder="0.00">
          <template #button><span class="muted">元</span></template>
        </van-field>
        <van-field v-model="form.originalPrice" label="原价" type="number" placeholder="可不填">
          <template #button><span class="muted">元</span></template>
        </van-field>
        <van-field
          v-model="cityLabel"
          label="交易城市"
          readonly
          is-link
          placeholder="选择城市"
          @click="cityPicker = true"
        />
      </div>
    </div>

    <div class="section">
      <div class="card">
        <div class="publish-row">
          <div class="publish-label">分类</div>
          <div class="publish-chips">
            <van-tag
              v-for="item in categories"
              :key="item"
              :type="form.category === item ? 'primary' : 'default'"
              size="medium"
              class="publish-chip"
              @click="form.category = item"
            >
              {{ item }}
            </van-tag>
          </div>
        </div>
        <div class="publish-row">
          <div class="publish-label">成色</div>
          <div class="publish-chips">
            <van-tag
              v-for="item in conditions"
              :key="item"
              :type="form.condition === item ? 'primary' : 'default'"
              size="medium"
              class="publish-chip"
              @click="form.condition = item"
            >
              {{ item }}
            </van-tag>
          </div>
        </div>
      </div>
    </div>

    <div class="section">
      <div class="card">
        <van-field
          v-model="form.description"
          label="详细说明"
          type="textarea"
          rows="4"
          maxlength="800"
          show-word-limit
          placeholder="入手时间、瑕疵、配件、面交地点，写清楚更好卖"
        />
        <van-field v-model="form.imageUrl" label="图片地址" placeholder="可选，填 http(s) 图片链接" />
        <p class="muted publish-tip">
          暂时没有接图片上传，先支持图片链接；不填会用分类占位图。
        </p>
      </div>
    </div>

    <div class="section">
      <div class="card publish-preview">
        <div class="card__title">发布后效果</div>
        <div class="preview-row">
          <div
            class="preview-cover"
            :style="{ background: theme.background, color: theme.color }"
          >
            <van-icon :name="theme.icon" />
          </div>
          <div class="preview-info">
            <div class="preview-title">{{ form.title || '你的闲置标题' }}</div>
            <div class="preview-price">¥{{ form.price || '0.00' }}</div>
            <div class="muted">{{ form.condition }} · {{ cityLabel || '同城' }}</div>
          </div>
        </div>
      </div>
    </div>

    <div class="bottom-bar">
      <van-button type="primary" block round :loading="submitting" @click="onSubmit">发布闲置</van-button>
      <p class="muted publish-foot">发布免费；买家付款后钱先留在平台，确认收货再结算。</p>
    </div>

    <CityPicker v-model:show="cityPicker" :value="form.cityCode" @select="onSelectCity" />
  </div>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showSuccessToast, showToast } from 'vant'
import CityPicker from '@/components/CityPicker.vue'
import { createSecondhandItem } from '@/api/secondhand'
import { SECONDHAND_CATEGORIES, SECONDHAND_CONDITIONS, categoryTheme } from '@/constants/secondhand'
import { cityNameOf } from '@/constants/regions'

const router = useRouter()
const categories = SECONDHAND_CATEGORIES
const conditions = SECONDHAND_CONDITIONS
const submitting = ref(false)
const cityPicker = ref(false)
const form = reactive({
  title: '',
  price: '',
  originalPrice: '',
  category: '教材',
  condition: '九成新',
  cityCode: '513401',
  description: '',
  imageUrl: ''
})

const cityLabel = computed({
  get: () => (form.cityCode ? cityNameOf(form.cityCode) : ''),
  set: () => {}
})
const theme = computed(() => categoryTheme(form.category))

function onSelectCity({ code }) {
  form.cityCode = code
}

function validate() {
  if (form.title.trim().length < 2) return '标题至少 2 个字'
  if (Number(form.price) <= 0) return '售价要大于 0'
  if (form.originalPrice && Number(form.originalPrice) < Number(form.price)) return '原价不能低于售价'
  if (!form.cityCode) return '选一下交易城市'
  return ''
}

async function onSubmit() {
  const message = validate()
  if (message) {
    showToast(message)
    return
  }
  submitting.value = true
  try {
    const result = await createSecondhandItem({
      title: form.title.trim(),
      price: Number(form.price),
      originalPrice: Number(form.originalPrice || 0),
      category: form.category,
      condition: form.condition,
      cityCode: form.cityCode,
      description: form.description.trim(),
      imageUrl: form.imageUrl.trim()
    })
    showSuccessToast('发布成功，等买家来聊')
    router.replace(`/market/${result.item.itemId}`)
  } catch (e) {
    showToast(e.message || '发布失败')
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.card__title {
  font-size: 15px;
  font-weight: 600;
  margin-bottom: 12px;
}

.publish-row {
  padding: 10px 0;
}

.publish-row + .publish-row {
  border-top: 1px solid var(--mida-border);
}

.publish-label {
  font-size: 14px;
  margin-bottom: 8px;
}

.publish-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.publish-chip {
  padding: 4px 10px;
}

.publish-tip {
  margin: 6px 0 0;
  line-height: 1.6;
}

.publish-preview {
  background: #fffaf6;
}

.preview-row {
  display: flex;
  gap: 10px;
  align-items: center;
}

.preview-cover {
  flex: none;
  width: 72px;
  height: 72px;
  border-radius: 10px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 30px;
}

.preview-info {
  min-width: 0;
}

.preview-title {
  font-size: 14px;
  font-weight: 600;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.preview-price {
  margin: 4px 0;
  color: #e8590c;
  font-size: 17px;
  font-weight: 600;
}

.publish-foot {
  margin: 8px 0 0;
  text-align: center;
}
</style>
