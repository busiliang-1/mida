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
      <div class="pay-dialog__head">
        <span class="pay-dialog__title">{{ title }}</span>
        <span v-if="amount" class="pay-dialog__amount">¥{{ formatAmount(amount) }}</span>
      </div>
      <p class="pay-dialog__tip">{{ tip }}</p>

      <template v-if="needSetup">
        <div class="pay-dialog__setup">
          <div class="pay-dialog__setup-title">还没有设置支付密码</div>
          <p class="muted">付款前需要先设置 6 位数字支付密码，设置后所有转账、支付都用它确认。</p>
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
        <van-password-input
          :value="password"
          :length="6"
          :focused="keyboardShow"
          :gutter="8"
          :mask="true"
          @focus="keyboardShow = true"
        />
        <van-number-keyboard
          v-model="password"
          :show="keyboardShow"
          :maxlength="6"
          safe-area-inset-bottom
          @blur="keyboardShow = false"
        />
        <div class="pay-dialog__actions">
          <van-button block round :disabled="submitting" @click="onUpdateShow(false)">取消</van-button>
          <van-button
            type="primary"
            block
            round
            :loading="submitting"
            :disabled="password.length !== 6"
            @click="onConfirm"
          >
            确认支付
          </van-button>
        </div>
        <p v-if="errorMsg" class="pay-dialog__error">{{ errorMsg }}</p>
        <p class="muted pay-dialog__foot">
          密码以圆点显示，输入过程不留明文。还可尝试 {{ remainAttempts }} 次，
          连续错误 5 次将冻结支付 1 小时。
        </p>
      </template>
    </div>
  </van-popup>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { showToast } from 'vant'
import { getPayPasswordState } from '@/api/auth'

const props = defineProps({
  show: { type: Boolean, default: false },
  title: { type: String, default: '请输入支付密码' },
  tip: { type: String, default: '为保障资金安全，本次操作需要支付密码确认。' },
  amount: { type: [Number, String], default: '' }
})
const emit = defineEmits(['update:show', 'confirm'])

const router = useRouter()
const password = ref('')
const keyboardShow = ref(false)
const submitting = ref(false)
const payPasswordSet = ref(true)
const frozenSeconds = ref(0)
const remainAttempts = ref(5)
const errorMsg = ref('')

const needSetup = computed(() => payPasswordSet.value === false)
const frozen = computed(() => frozenSeconds.value > 0)
const freezeMinutes = computed(() => Math.max(1, Math.ceil(frozenSeconds.value / 60)))

watch(
  () => props.show,
  async (visible) => {
    if (!visible) {
      keyboardShow.value = false
      return
    }
    password.value = ''
    submitting.value = false
    errorMsg.value = ''
    keyboardShow.value = true
    // 每次打开都问一次后端：既要避免"刚在别处设置好回来仍提示未设置"，
    // 也要在已被冻结时直接告知，而不是让用户白输六位再报错。
    try {
      const state = await getPayPasswordState()
      payPasswordSet.value = state?.set !== false
      frozenSeconds.value = Number(state?.freezeSeconds || 0)
      remainAttempts.value = Number(state?.remainAttempts ?? 5)
      if (frozen.value) {
        keyboardShow.value = false
      }
    } catch (e) {
      payPasswordSet.value = true
    }
  }
)

function formatAmount(value) {
  const number = Number(value || 0)
  return number.toFixed(2)
}

function onUpdateShow(value) {
  if (submitting.value && value === false) return
  emit('update:show', value)
}

function goSetup() {
  emit('update:show', false)
  router.push({ path: '/security', query: { focus: 'pay' } })
}

function onConfirm() {
  if (password.value.length !== 6) {
    showToast('请输入 6 位支付密码')
    return
  }
  // 关闭键盘，父组件拿到密码后自行决定何时真正扣款
  keyboardShow.value = false
  emit('confirm', password.value)
}

/** 供父组件在请求失败时复用弹窗并展示错误（密码错、冻结都能给到具体原因） */
function reset(message) {
  password.value = ''
  submitting.value = false
  errorMsg.value = message || ''
  if (frozen.value) {
    keyboardShow.value = false
  }
}

/** 后端返回冻结时，父组件把剩余秒数回填进来，弹窗立刻切成冻结态 */
function freeze(seconds) {
  frozenSeconds.value = Number(seconds || 3600)
  password.value = ''
  submitting.value = false
  keyboardShow.value = false
}

/** 密码错一次，剩余次数就地减一，不用重新打开弹窗才更新 */
function decreaseAttempt() {
  remainAttempts.value = Math.max(0, remainAttempts.value - 1)
}

// 密码错 → 剩余次数 -1 并提示；被冻结 → 直接切成冻结态，不再让用户重复输入
function onGlobalPayError(event) {
  const { code, message } = event.detail || {}
  if (code === 5006) {
    freeze(3600)
    errorMsg.value = message || '支付密码连续错误，账号已冻结 1 小时'
    return
  }
  if (code === 5003) {
    decreaseAttempt()
    errorMsg.value = message || '支付密码错误，请重新输入'
  }
}

onMounted(() => window.addEventListener('mida:pay-error', onGlobalPayError))
onBeforeUnmount(() => window.removeEventListener('mida:pay-error', onGlobalPayError))

defineExpose({
  reset,
  freeze,
  decreaseAttempt,
  setSubmitting: (value) => (submitting.value = value)
})
</script>

<style scoped>
.pay-dialog__body {
  padding: 18px 16px calc(16px + env(safe-area-inset-bottom));
}

.pay-dialog__head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
}

.pay-dialog__title {
  font-size: 16px;
  font-weight: 600;
}

.pay-dialog__amount {
  font-size: 20px;
  font-weight: 700;
  color: var(--mida-primary-deep);
}

.pay-dialog__tip {
  margin: 6px 0 14px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--mida-text-weak);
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

.pay-dialog__actions {
  display: flex;
  gap: 10px;
  margin-top: 16px;
}

.pay-dialog__foot {
  margin: 10px 0 0;
  line-height: 1.6;
}

.pay-dialog__error {
  margin: 10px 0 0;
  font-size: 12px;
  color: #ee0a24;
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
