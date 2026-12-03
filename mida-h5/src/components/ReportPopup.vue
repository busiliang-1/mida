<template>
  <van-popup
    :show="show"
    position="bottom"
    round
    class="report-popup"
    @update:show="(value) => emit('update:show', value)"
  >
    <div class="report">
      <div class="report__title">提交举报</div>
      <p class="muted report__tip">{{ tip }}</p>

      <van-radio-group v-model="reason" class="report__reasons">
        <van-cell
          v-for="item in reasons"
          :key="item.value"
          :title="item.label"
          clickable
          @click="reason = item.value"
        >
          <template #right-icon>
            <van-radio :name="item.value" />
          </template>
        </van-cell>
      </van-radio-group>

      <van-field
        v-model="evidence"
        type="textarea"
        rows="2"
        autosize
        maxlength="100"
        show-word-limit
        placeholder="补充说明（选填），例如时间、具体经过"
      />

      <van-button type="primary" block round :loading="submitting" class="report__submit" @click="onSubmit">
        提交举报
      </van-button>
      <p class="muted report__tip">举报由平台人工处理；同一对象重复提交会被幂等键拦截。</p>
    </div>
  </van-popup>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { showSuccessToast, showToast } from 'vant'
import { createReport } from '@/api/risk'

const REPORT_REASONS = {
  1: [
    { value: 1, label: '骚扰、辱骂或威胁' },
    { value: 2, label: '虚假身份或冒充他人' },
    { value: 3, label: '诱导私下交易、诈骗' },
    { value: 4, label: '其他违规行为' }
  ],
  2: [
    { value: 1, label: '虚假信息或造谣' },
    { value: 2, label: '内容低俗或违规' },
    { value: 3, label: '广告、引流或诱导交易' },
    { value: 4, label: '其他违规内容' }
  ],
  3: [
    { value: 1, label: '发送骚扰或广告信息' },
    { value: 2, label: '欺诈、诱导转账' },
    { value: 3, label: '泄露他人隐私' },
    { value: 4, label: '其他违规行为' }
  ],
  4: [
    { value: 1, label: '收款方欺诈' },
    { value: 2, label: '金额或用途不符' },
    { value: 3, label: '被诱导转账' },
    { value: 4, label: '其他问题' }
  ],
  5: [
    { value: 1, label: '虚假商品信息' },
    { value: 2, label: '违禁品或假冒商品' },
    { value: 3, label: '诱导私下交易、诈骗' },
    { value: 4, label: '其他违规内容' }
  ],
  6: [
    { value: 1, label: '虚假活动信息' },
    { value: 2, label: '内容低俗或违规' },
    { value: 3, label: '诱导线下交易' },
    { value: 4, label: '其他违规内容' }
  ]
}

const props = defineProps({
  show: { type: Boolean, default: false },
  targetType: { type: Number, default: 1 },
  targetId: { type: String, default: '' }
})
const emit = defineEmits(['update:show'])

const reasons = computed(() => REPORT_REASONS[props.targetType] || REPORT_REASONS[1])
const reason = ref(1)
const evidence = ref('')
const submitting = ref(false)

const tip = computed(() => {
  const map = {
    1: '举报对象：用户',
    2: '举报对象：这条动态',
    3: '举报对象：当前会话',
    4: '举报对象：该笔转账',
    5: '举报对象：该二手商品',
    6: '举报对象：该搭子需求'
  }
  return map[props.targetType] || '举报对象：用户'
})

watch(
  () => props.show,
  (visible) => {
    if (!visible) return
    reason.value = 1
    evidence.value = ''
  }
)

async function onSubmit() {
  if (!props.targetId) {
    showToast('缺少举报对象')
    return
  }
  submitting.value = true
  try {
    await createReport({
      targetType: Number(props.targetType),
      targetId: String(props.targetId),
      reason: Number(reason.value),
      evidenceRef: evidence.value.trim() || undefined
    })
    showSuccessToast('举报已提交')
    emit('update:show', false)
  } catch (e) {
    if (e.code !== 2001) showToast(e.message)
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.report {
  padding: 18px 16px calc(18px + env(safe-area-inset-bottom));
}

.report__title {
  font-size: 16px;
  font-weight: 600;
}

.report__tip {
  margin: 6px 0 10px;
  line-height: 1.6;
}

.report__reasons {
  border: 1px solid var(--mida-border);
  border-radius: 10px;
  overflow: hidden;
}

.report__submit {
  margin-top: 14px;
}
</style>
