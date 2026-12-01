<template>
  <div class="page wallet">
    <van-nav-bar title="钱包" fixed placeholder />

    <div class="section">
      <StateView :loading="loading" :error="error" :empty="false" @retry="load">
        <div v-if="wallet" class="card wallet__card">
          <div class="muted">可用余额</div>
          <div class="wallet__amount amount">¥{{ formatAmount(wallet.available) }}</div>
          <div class="wallet__rows">
            <div class="wallet__row">
              <span class="muted">冻结金额</span>
              <span class="amount">¥{{ formatAmount(wallet.frozen) }}</span>
            </div>
            <div class="wallet__row">
              <span class="muted">当日剩余额度</span>
              <span class="amount">¥{{ formatAmount(wallet.remainQuota) }}</span>
            </div>
          </div>
        </div>
        <div v-else class="card">
          <van-empty description="钱包账户尚未开通" />
          <div class="wallet__empty-action">
            <van-button size="small" type="primary" plain :loading="loading" @click="load">重新查询</van-button>
          </div>
        </div>
      </StateView>
    </div>

    <div class="section">
      <div class="card wallet__actions">
        <van-button type="primary" block round icon="balance-pay" @click="router.push('/transfer')">
          发起转账
        </van-button>
        <van-button block round plain icon="gold-coin-o" class="wallet__recharge-btn" @click="rechargeSheet = true">
          充值钱包
        </van-button>
      </div>
    </div>

    <div class="section wallet__links">
      <van-cell-group inset>
        <van-cell title="转账记录" value="查看进度、撤销延迟转账" icon="orders-o" is-link to="/transfers" />
        <van-cell title="支付记录" value="会员 / 二手 / 充值" icon="balance-list-o" is-link to="/transfers?tab=pay" />
        <van-cell title="会员中心" value="套餐与权益" icon="gem-o" is-link to="/membership" />
        <van-cell title="认证与权益" value="等级、额度" icon="shield-o" is-link to="/auth" />
      </van-cell-group>
    </div>

    <van-popup v-model:show="rechargeSheet" position="bottom" round>
      <div class="wallet__recharge">
        <div class="wallet__recharge-title">充值到钱包</div>
        <p class="muted">单笔 0.01 - 5000 元，充值成功后余额立即到账，可用于转账、会员、二手支付。</p>
        <van-field
          v-model="rechargeAmount"
          type="number"
          label="充值金额"
          placeholder="请输入金额，最多两位小数"
        >
          <template #button><span class="muted">元</span></template>
        </van-field>
        <div class="wallet__recharge-quick">
          <span
            v-for="preset in rechargePresets"
            :key="preset"
            :class="['wallet__recharge-item', { 'wallet__recharge-item--on': Number(rechargeAmount) === preset }]"
            @click="rechargeAmount = String(preset)"
          >
            ¥{{ preset }}
          </span>
        </div>
        <van-button
          type="primary"
          block
          round
          :disabled="!canRecharge"
          @click="onRechargeNext"
        >
          下一步：输入支付密码
        </van-button>
      </div>
    </van-popup>

    <PayPasswordDialog
      v-model:show="payDialogShow"
      title="充值支付密码"
      :amount="rechargeAmount"
      tip="为保障资金安全，充值需要支付密码确认。"
      @confirm="onRechargeConfirm"
    />

    <div class="section">
      <div class="card wallet__tips">
        <div class="wallet__tips-title">资金规则提示</div>
        <ul class="muted">
          <li>中风险转账会延迟到账，延迟期内可撤销。</li>
          <li>余额不足返回 3001，超额或超频返回 3002，风控拦截返回 3003。</li>
          <li>平台不沉淀资金，余额仅作账务镜像。</li>
        </ul>
      </div>
    </div>

    <TabBar />
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showSuccessToast, showToast } from 'vant'
import StateView from '@/components/StateView.vue'
import TabBar from '@/components/TabBar.vue'
import PayPasswordDialog from '@/components/PayPasswordDialog.vue'
import { getWallet, rechargeWallet } from '@/api/trade'
import { getPayPasswordState } from '@/api/auth'
import { toastPayFailure } from '@/utils/payError'

const router = useRouter()
const wallet = ref(null)
const loading = ref(false)
const error = ref(null)
const rechargeSheet = ref(false)
const rechargeAmount = ref('')
const rechargePresets = [50, 100, 200, 500]
const payDialogShow = ref(false)
const submitting = ref(false)
// 没设置支付密码时不让进支付弹窗，先去设置页，和转账保持一致
const payReady = ref(null)

const canRecharge = computed(() => {
  const amount = Number(rechargeAmount.value)
  return Boolean(rechargeAmount.value) && !Number.isNaN(amount) && amount > 0 && amount <= 5000
})

function formatAmount(value) {
  const number = Number(value ?? 0)
  return number.toFixed(2)
}

async function load() {
  loading.value = true
  error.value = null
  try {
    wallet.value = await getWallet()
  } catch (e) {
    error.value = e
  } finally {
    loading.value = false
  }
}

async function checkPayPassword() {
  try {
    const state = await getPayPasswordState()
    // 只有明确 set=false 才算"没设过"，字段缺失时放行交给后端 5002 兜底
    payReady.value = typeof state?.set === 'boolean' ? state.set : true
  } catch (e) {
    payReady.value = true
  }
}

async function onRechargeNext() {
  if (!canRecharge.value) {
    showToast('充值金额需在 0.01 - 5000 元之间')
    return
  }
  if (payReady.value !== true) {
    await checkPayPassword()
  }
  if (payReady.value === false) {
    rechargeSheet.value = false
    router.push({ path: '/security', query: { focus: 'pay' } })
    showToast('请先设置 6 位支付密码')
    return
  }
  rechargeSheet.value = false
  payDialogShow.value = true
}

async function onRechargeConfirm(payPassword) {
  submitting.value = true
  try {
    const result = await rechargeWallet({ amount: Number(rechargeAmount.value), payPassword })
    payDialogShow.value = false
    rechargeAmount.value = ''
    showSuccessToast(`充值成功，余额 ¥${formatAmount(result?.available)}`)
    await load()
  } catch (e) {
    toastPayFailure(e)
  } finally {
    submitting.value = false
  }
}

onMounted(() => {
  load()
  checkPayPassword()
})
</script>

<style scoped>
.wallet__card {
  position: relative;
  overflow: hidden;
  background: linear-gradient(135deg, #ff9a6b, #ff6b35);
  color: #fff;
  box-shadow: 0 14px 30px rgba(255, 106, 53, 0.24);
}

.wallet__card::after {
  content: '';
  position: absolute;
  width: 130px;
  height: 130px;
  right: -54px;
  top: -64px;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.16);
}

.wallet__card .muted {
  color: rgba(255, 255, 255, 0.8);
}

.wallet__amount {
  font-size: 30px;
  font-weight: 700;
  margin: 6px 0 14px;
}

.wallet__rows {
  border-top: 1px solid rgba(255, 255, 255, 0.3);
  padding-top: 10px;
}

.wallet__row {
  display: flex;
  justify-content: space-between;
  padding: 4px 0;
  font-size: 13px;
}

.wallet__row .amount {
  color: #fff;
}

.wallet__actions {
  padding: 10px;
  background: transparent;
  border: 0;
  box-shadow: none;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.wallet__recharge {
  padding: 18px 16px calc(16px + env(safe-area-inset-bottom));
}

.wallet__recharge-title {
  font-size: 16px;
  font-weight: 600;
}

.wallet__recharge p {
  margin: 6px 0 12px;
  line-height: 1.6;
}

.wallet__recharge-quick {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  padding: 12px 0 16px;
}

.wallet__recharge-item {
  padding: 6px 14px;
  border-radius: 14px;
  background: #f2f3f5;
  font-size: 13px;
}

.wallet__recharge-item--on {
  background: #ffe7d9;
  color: var(--mida-primary);
  font-weight: 600;
}

.wallet__links {
  padding-top: 0;
}

.wallet__empty-action {
  text-align: center;
  padding-bottom: 8px;
}

.wallet__tips-title {
  font-size: 14px;
  font-weight: 600;
  margin-bottom: 8px;
}

.wallet__tips ul {
  margin: 0;
  padding-left: 18px;
  line-height: 1.8;
}
</style>
