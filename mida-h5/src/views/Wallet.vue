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
      </div>
    </div>

    <div class="section wallet__links">
      <van-cell-group inset>
        <van-cell title="转账记录" value="查看进度、撤销延迟转账" icon="orders-o" is-link to="/transfers" />
        <van-cell title="会员中心" value="套餐与权益" icon="gem-o" is-link to="/membership" />
        <van-cell title="认证与权益" value="等级、额度" icon="shield-o" is-link to="/auth" />
      </van-cell-group>
    </div>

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
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import StateView from '@/components/StateView.vue'
import TabBar from '@/components/TabBar.vue'
import { getWallet } from '@/api/trade'

const router = useRouter()
const wallet = ref(null)
const loading = ref(false)
const error = ref(null)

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

onMounted(load)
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
