<template>
  <div class="page security">
    <van-nav-bar title="安全中心" left-arrow fixed placeholder @click-left="router.back()" />

    <div class="security__section">
      <van-cell-group inset title="登录密码">
        <van-cell title="登录密码" :value="passwordSet ? '已设置' : '未设置'" icon="lock" />
        <van-field
          v-if="passwordSet"
          v-model="loginForm.oldPassword"
          type="password"
          label="原密码"
          placeholder="请输入当前登录密码"
        />
        <van-field
          v-model="loginForm.newPassword"
          type="password"
          label="新密码"
          placeholder="6-20 位，不能是纯数字"
        />
        <van-field
          v-model="loginForm.confirm"
          type="password"
          label="确认密码"
          placeholder="再输入一次新密码"
        />
      </van-cell-group>
      <div class="security__actions">
        <van-button type="primary" block round :loading="loginSaving" @click="onSaveLoginPassword">
          {{ passwordSet ? '修改登录密码' : '设置登录密码' }}
        </van-button>
      </div>
      <p class="muted security__tip">
        设置后可以用「手机号 + 密码」登录；注册仍然通过手机号验证码完成。
      </p>
    </div>

    <div ref="paySection" class="security__section">
      <van-cell-group inset title="支付密码">
        <van-cell title="支付密码" :value="payPasswordSet ? '已设置' : '未设置'" icon="shield-o" />
        <van-field
          v-if="payPasswordSet"
          v-model="payForm.oldPayPassword"
          type="password"
          maxlength="6"
          label="原支付密码"
          placeholder="6 位数字"
        />
        <van-field
          v-model="payForm.newPayPassword"
          type="password"
          maxlength="6"
          label="新支付密码"
          placeholder="6 位数字"
        />
        <van-field
          v-model="payForm.confirm"
          type="password"
          maxlength="6"
          label="确认密码"
          placeholder="再输入一次"
        />
      </van-cell-group>
      <div class="security__actions">
        <van-button type="primary" block round :loading="paySaving" @click="onSavePayPassword">
          {{ payPasswordSet ? '修改支付密码' : '设置支付密码' }}
        </van-button>
      </div>
      <p class="muted security__tip">
        转账、会员开通、二手下单、钱包充值都必须输入支付密码，密码由 6 位数字组成。
      </p>
    </div>

    <div class="security__section">
      <van-cell-group inset title="黑名单">
        <van-cell
          v-for="item in blockedUsers"
          :key="item.userId"
          :title="item.nickname || `用户 ${item.userId}`"
          :label="`L${item.authLevel || 1} · 已拉黑`"
        >
          <template #right-icon>
            <van-button size="mini" plain type="primary" @click="onUnblock(item)">解除拉黑</van-button>
          </template>
        </van-cell>
        <van-cell v-if="!blockedUsers.length" title="暂无拉黑用户" />
      </van-cell-group>
    </div>
  </div>
</template>

<script setup>
import { nextTick, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showSuccessToast, showToast } from 'vant'
import {
  getPasswordState,
  getPayPasswordState,
  listBlacklist,
  setLoginPassword,
  setPayPassword,
  unblockUser
} from '@/api/auth'

const router = useRouter()
const route = useRoute()

const passwordSet = ref(false)
const payPasswordSet = ref(false)
const loginSaving = ref(false)
const paySaving = ref(false)
const blockedUsers = ref([])
const paySection = ref(null)

const loginForm = reactive({ oldPassword: '', newPassword: '', confirm: '' })
const payForm = reactive({ oldPayPassword: '', newPayPassword: '', confirm: '' })

async function load() {
  try {
    const [passwordState, payState] = await Promise.all([getPasswordState(), getPayPasswordState()])
    passwordSet.value = passwordState?.set === true
    payPasswordSet.value = payState?.set === true
  } catch (e) {
    showToast(e.message)
  }
  try {
    const data = await listBlacklist()
    blockedUsers.value = data?.list || []
  } catch (e) {
    blockedUsers.value = []
  }
}

async function onSaveLoginPassword() {
  if (!/^.{6,20}$/.test(loginForm.newPassword)) {
    showToast('新密码需 6-20 位')
    return
  }
  if (/^\d+$/.test(loginForm.newPassword)) {
    showToast('登录密码不能是纯数字')
    return
  }
  if (loginForm.newPassword !== loginForm.confirm) {
    showToast('两次输入的新密码不一致')
    return
  }
  if (passwordSet.value && !loginForm.oldPassword) {
    showToast('请输入原登录密码')
    return
  }
  loginSaving.value = true
  try {
    await setLoginPassword({
      oldPassword: passwordSet.value ? loginForm.oldPassword : null,
      newPassword: loginForm.newPassword
    })
    showSuccessToast(passwordSet.value ? '登录密码已修改' : '登录密码已设置')
    loginForm.oldPassword = ''
    loginForm.newPassword = ''
    loginForm.confirm = ''
    passwordSet.value = true
  } catch (e) {
    showToast(e.message)
  } finally {
    loginSaving.value = false
  }
}

async function onSavePayPassword() {
  if (!/^\d{6}$/.test(payForm.newPayPassword)) {
    showToast('支付密码必须是 6 位数字')
    return
  }
  if (payForm.newPayPassword !== payForm.confirm) {
    showToast('两次输入的支付密码不一致')
    return
  }
  if (payPasswordSet.value && !payForm.oldPayPassword) {
    showToast('请输入原支付密码')
    return
  }
  paySaving.value = true
  try {
    await setPayPassword({
      oldPayPassword: payPasswordSet.value ? payForm.oldPayPassword : null,
      newPayPassword: payForm.newPayPassword
    })
    showSuccessToast(payPasswordSet.value ? '支付密码已修改' : '支付密码已设置')
    payForm.oldPayPassword = ''
    payForm.newPayPassword = ''
    payForm.confirm = ''
    payPasswordSet.value = true
  } catch (e) {
    showToast(e.message)
  } finally {
    paySaving.value = false
  }
}

async function onUnblock(item) {
  try {
    await unblockUser(item.userId)
    showSuccessToast('已解除拉黑')
    blockedUsers.value = blockedUsers.value.filter((u) => String(u.userId) !== String(item.userId))
  } catch (e) {
    showToast(e.message)
  }
}

onMounted(() => {
  load()
  if (route.query.focus === 'pay') {
    // 从转账/支付弹窗跳过来时直接滚到支付密码区域，用户不用自己往下找
    payForm.newPayPassword = ''
    nextTick(() => {
      paySection.value?.scrollIntoView({ behavior: 'smooth', block: 'start' })
    })
  }
})
</script>

<style scoped>
.security {
  padding-bottom: 28px;
}

.security__section {
  padding-top: 12px;
}

.security__actions {
  padding: 12px 16px 0;
}

.security__tip {
  padding: 8px 20px 0;
  line-height: 1.6;
}
</style>
