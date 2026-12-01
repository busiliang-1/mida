<template>
  <van-popup
    :show="show"
    position="bottom"
    round
    class="pay-dialog"
    :close-on-click-overlay="!submitting"
    @update:show="onUpdateShow"
  >
    <div class="pay-dialog__body">
      <div class="pay-dialog__bar">
        <van-icon name="cross" class="pay-dialog__close" @click.stop="onUpdateShow(false)" />
        <span class="pay-dialog__title">{{ title }}</span>
        <span class="pay-dialog__bar-holder" />
      </div>

      <div v-if="amount" class="pay-dialog__amount">¥{{ formatAmount(amount) }}</div>
      <p class="pay-dialog__tip">{{ tip }}</p>

      <template v-if="needSetup">
        <div class="pay-dialog__setup">
          <div class="pay-dialog__setup-title">还没有设置支付密码</div>
          <p class="muted">
            按实名认证的资金规则，转账、充值、下单前必须先设置 6 位数字支付密码。
            设置完回到本页就能继续付款。
          </p>
          <van-button type="primary" block round @click="goSetup">去设置支付密码</van-button>
        </div>
      </template>

      <template v-else-if="frozen">
        <div class="pay-dialog__frozen">
          <van-icon name="warning-o" size="22" color="#ee0a24" />
          <div>
            <div class="pay-dialog__frozen-title">账号已冻结支付功能</div>
            <p class="muted">
              支付密码连续错误 5 次，为保护资金安全已冻结 1 小时，
              约 {{ freezeMinutes }} 分钟后可再次尝试，期间无法支付与转账。
            </p>
          </div>
        </div>
        <van-button block round @click="onUpdateShow(false)">我知道了</van-button>
      </template>

      <template v-else>
        <!-- 微信支付同款：六位输入框，默认密文圆点，点"显示密码"才变明文 -->
        <div class="pay-dialog__dots" :class="{ 'pay-dialog__dots--error': !!errorMsg }">
          <div v-for="index in length" :key="index" class="pay-dialog__dot">
            <template v-if="password[index - 1]">
              {{ displayChar(password[index - 1], revealed) }}
            </template>
          </div>
        </div>

        <div class="pay-dialog__reveal" @click="revealed = !revealed">
          <van-icon :name="revealed ? 'eye-o' : 'closed-eye'" />
          <span>{{ revealed ? '隐藏密码' : '显示密码' }}</span>
        </div>

        <p v-if="errorMsg" class="pay-dialog__error">{{ errorMsg }}</p>
        <p v-else class="muted pay-dialog__foot">
          还可尝试 {{ remainAttempts }} 次，连续错误 5 次将冻结支付 1 小时。
        </p>

        <div class="pay-dialog__keys">
          <button
            v-for="(key, index) in keypad"
            :key="index"
            type="button"
            class="pay-dialog__key"
            :class="{ 'pay-dialog__key--fn': key.fn || !key.label }"
            :disabled="submitting || (key.fn ? false : !key.label)"
            @click="onKey(key)"
          >
            <span v-if="key.fn === 'backspace'" class="pay-dialog__backspace">⌫</span>
            <span v-else>{{ key.label }}</span>
          </button>
        </div>

        <div class="pay-dialog__actions">
          <span class="pay-dialog__link" @click="goSetup">忘记密码？</span>
          <span class="pay-dialog__link" @click="onUpdateShow(false)">取消</span>
        </div>
      </template>
    </div>
  </van-popup>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { showToast } from 'vant'
import { getPayPasswordState } from '@/api/auth'
import { PAY_PASSWORD_LENGTH, applyKey, displayChar } from '@/utils/payKeys'

const props = defineProps({
  show: { type: Boolean, default: false },
  title: { type: String, default: '请输入支付密码' },
  tip: { type: String, default: '为保障资金安全，本次操作需要支付密码确认。' },
  amount: { type: [Number, String], default: '' }
})
const emit = defineEmits(['update:show', 'confirm'])

const router = useRouter()
const length = PAY_PASSWORD_LENGTH
const password = ref('')
const revealed = ref(false)
const submitting = ref(false)
const payPasswordSet = ref(true)
const frozenSeconds = ref(0)
const remainAttempts = ref(5)
const errorMsg = ref('')
let submitTimer = null

const keypad = [
  { label: '1' }, { label: '2' }, { label: '3' },
  { label: '4' }, { label: '5' }, { label: '6' },
  { label: '7' }, { label: '8' }, { label: '9' },
  { label: '' }, { label: '0' }, { label: '', fn: 'backspace' }
]

const needSetup = computed(() => payPasswordSet.value === false)
const frozen = computed(() => frozenSeconds.value > 0)
const freezeMinutes = computed(() => Math.max(1, Math.ceil(frozenSeconds.value / 60)))

function clearSubmitTimer() {
  if (submitTimer) {
    clearTimeout(submitTimer)
    submitTimer = null
  }
}

watch(
  () => props.show,
  async (visible) => {
    if (!visible) {
      clearSubmitTimer()
      submitting.value = false
      return
    }
    password.value = ''
    revealed.value = false
    submitting.value = false
    errorMsg.value = ''
    // 每次打开都问一次后端：既要避免"刚在别处设置好回来仍提示未设置"，
    // 也要在已被冻结时直接告知，而不是让用户白输六位再报错。
    try {
      const state = await getPayPasswordState()
      payPasswordSet.value = state?.set !== false
      frozenSeconds.value = Number(state?.freezeSeconds || 0)
      remainAttempts.value = Number(state?.remainAttempts ?? 5)
    } catch (e) {
      payPasswordSet.value = true
    }
  }
)

function formatAmount(value) {
  return Number(value || 0).toFixed(2)
}

function onUpdateShow(value) {
  if (submitting.value && value === false) return
  emit('update:show', value)
}

function goSetup() {
  emit('update:show', false)
  router.push({ path: '/security', query: { focus: 'pay' } })
}

function onKey(key) {
  if (submitting.value) return
  errorMsg.value = ''
  const result = applyKey(password.value, key, length)
  password.value = result.value
  // 和微信一样：输满 6 位自动提交，不用再点确认
  if (result.submitted) {
    clearSubmitTimer()
    submitting.value = true
    submitTimer = setTimeout(() => {
      submitTimer = null
      emit('confirm', password.value)
    }, 120)
  }
}

/** 供父组件在请求失败时复用弹窗并展示错误（密码错、冻结都能给到具体原因） */
function reset(message) {
  clearSubmitTimer()
  password.value = ''
  revealed.value = false
  submitting.value = false
  errorMsg.value = message || ''
}

/** 后端返回冻结时，父组件把剩余秒数回填进来，弹窗立刻切成冻结态 */
function freeze(seconds) {
  clearSubmitTimer()
  frozenSeconds.value = Number(seconds || 3600)
  password.value = ''
  submitting.value = false
}

/** 密码错一次，剩余次数就地减一，不用重新打开弹窗才更新 */
function decreaseAttempt() {
  remainAttempts.value = Math.max(0, remainAttempts.value - 1)
}

// 支付类错误就地反馈：密码错清空重输，冻结切成冻结态，未设置密码切到设置引导
function onPayError(event) {
  const { code, message } = event.detail || {}
  clearSubmitTimer()
  submitting.value = false
  if (code === 5006) {
    freeze(3600)
    errorMsg.value = message || '支付密码连续错误，账号已冻结 1 小时'
    return
  }
  if (code === 5003) {
    decreaseAttempt()
    password.value = ''
    revealed.value = false
    errorMsg.value = message || '支付密码错误，请重新输入'
    return
  }
  if (code === 5002) {
    payPasswordSet.value = false
    return
  }
  // 余额不足、超限、风控拦截等：请求已结束，解锁键盘让用户能改密码重试
  password.value = ''
  errorMsg.value = message || ''
}

// 任何业务失败都解锁，避免"请求报错后键盘一直禁用、只能关掉弹窗"的尴尬
function onRequestSettled() {
  if (!submitting.value) return
  clearSubmitTimer()
  submitting.value = true
  setTimeout(() => {
    submitting.value = false
  }, 300)
}

onMounted(() => {
  window.addEventListener('mida:pay-error', onPayError)
  window.addEventListener('mida:request-failed', onRequestSettled)
})
onBeforeUnmount(() => {
  clearSubmitTimer()
  window.removeEventListener('mida:pay-error', onPayError)
  window.removeEventListener('mida:request-failed', onRequestSettled)
})

defineExpose({
  reset,
  freeze,
  decreaseAttempt,
  setSubmitting: (value) => (submitting.value = value)
})
</script>

<style scoped>
.pay-dialog__body {
  padding: 14px 16px calc(14px + env(safe-area-inset-bottom));
  /* 小屏（SE 之类）也能完整看到键盘，不裁掉底部按钮 */
  max-height: 88vh;
  overflow-y: auto;
}

.pay-dialog__bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  height: 28px;
}

.pay-dialog__close {
  font-size: 18px;
  color: var(--mida-text-weak);
  padding: 4px;
}

.pay-dialog__title {
  font-size: 16px;
  font-weight: 600;
}

.pay-dialog__bar-holder {
  width: 26px;
}

.pay-dialog__amount {
  margin-top: 6px;
  text-align: center;
  font-size: 30px;
  font-weight: 700;
  color: var(--mida-primary-deep);
}

.pay-dialog__tip {
  margin: 4px 0 14px;
  text-align: center;
  font-size: 12px;
  line-height: 1.6;
  color: var(--mida-text-weak);
}

.pay-dialog__dots {
  display: flex;
  margin: 0 auto;
  width: 282px;
  height: 48px;
  border: 1px solid var(--mida-border);
  border-radius: 10px;
  overflow: hidden;
  background: #fff;
}

.pay-dialog__dots--error {
  border-color: #ee0a24;
}

.pay-dialog__dot {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 20px;
  font-weight: 600;
  color: var(--mida-text);
  border-right: 1px solid var(--mida-border);
}

.pay-dialog__dot:last-child {
  border-right: 0;
}

.pay-dialog__reveal {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 4px;
  height: 32px;
  font-size: 12px;
  color: var(--mida-primary);
}

.pay-dialog__error {
  margin: 2px 0 0;
  text-align: center;
  font-size: 12px;
  color: #ee0a24;
  line-height: 1.6;
  min-height: 19px;
}

.pay-dialog__foot {
  margin: 2px 0 0;
  text-align: center;
  line-height: 1.6;
  min-height: 19px;
}

.pay-dialog__keys {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 6px;
  margin: 10px -6px 0;
  padding: 6px;
  border-radius: 12px;
  background: #f7f8fa;
}

.pay-dialog__key {
  height: 46px;
  border: 0;
  border-radius: 8px;
  background: #fff;
  box-shadow: 0 1px 0 rgba(0, 0, 0, 0.04);
  font-size: 20px;
  font-weight: 600;
  color: var(--mida-text);
  cursor: pointer;
}

.pay-dialog__key:active {
  background: #f2f3f5;
}

.pay-dialog__backspace {
  font-size: 20px;
  line-height: 1;
}

.pay-dialog__key--fn {
  background: transparent;
  box-shadow: none;
  color: var(--mida-text-weak);
}

.pay-dialog__actions {
  display: flex;
  justify-content: space-between;
  padding: 12px 4px 0;
}

.pay-dialog__link {
  font-size: 13px;
  color: var(--mida-text-weak);
  cursor: pointer;
}

.pay-dialog__setup-title {
  font-size: 14px;
  font-weight: 600;
  margin-bottom: 6px;
}

.pay-dialog__setup p {
  margin: 0 0 12px;
  line-height: 1.6;
}

.pay-dialog__frozen {
  display: flex;
  gap: 10px;
  padding: 12px;
  margin-bottom: 14px;
  border-radius: 10px;
  background: #fff1f0;
}

.pay-dialog__frozen-title {
  font-size: 14px;
  font-weight: 600;
  color: #ee0a24;
  margin-bottom: 4px;
}

.pay-dialog__frozen p {
  margin: 0;
  line-height: 1.6;
}
</style>
