<template>
  <div class="page login">
    <div class="login__brand">
      <div class="login__mark">觅</div>
      <div class="login__logo">觅搭</div>
      <p class="login__tagline">找搭子，从一场具体的活动开始</p>
    </div>

    <!-- 第一步：先选身份，选完才出现对应的登录 / 注册表单 -->
    <div v-if="!role" class="login__panel card login__roles">
      <div class="login__roles-title">选择登录身份</div>

      <button type="button" class="role-card" @click="pickRole('user')">
        <span class="role-card__icon">觅</span>
        <span class="role-card__body">
          <span class="role-card__name">用户端</span>
          <span class="role-card__desc">手机号 / 密码登录</span>
        </span>
        <span class="role-card__arrow">→</span>
      </button>

      <button type="button" class="role-card role-card--admin" @click="pickRole('admin')">
        <span class="role-card__icon role-card__icon--admin">搭</span>
        <span class="role-card__body">
          <span class="role-card__name">管理端</span>
          <span class="role-card__desc">运营后台账号登录</span>
        </span>
        <span class="role-card__arrow">→</span>
      </button>
    </div>

    <!-- 第二步：用户端表单 -->
    <div v-else-if="role === 'user'" class="login__panel card">
      <div class="login__role-bar">
        <span class="login__role-tag">用户端登录</span>
        <button type="button" class="login__role-switch" @click="backToRoles">切换身份</button>
      </div>

      <van-tabs v-model:active="mode" shrink @change="resetForm">
        <van-tab title="登录" name="login" />
        <van-tab title="新用户注册" name="register" />
      </van-tabs>

      <div v-if="mode === 'login'" class="login__methods">
        <button
          type="button"
          class="login__method"
          :class="{ 'login__method--active': loginMethod === 'phone' }"
          @click="switchMethod('phone')"
        >
          手机号
        </button>
        <button
          type="button"
          class="login__method"
          :class="{ 'login__method--active': loginMethod === 'password' }"
          @click="switchMethod('password')"
        >
          账号密码
        </button>
      </div>

      <template v-if="mode === 'login' && loginMethod === 'phone'">
        <van-field
          v-model="form.phone"
          label="手机号"
          type="tel"
          maxlength="11"
          placeholder="11 位手机号"
          clearable
        />
        <van-field
          v-model="form.code"
          label="验证码"
          type="digit"
          maxlength="6"
          placeholder="6 位验证码"
        >
          <template #button>
            <van-button size="small" plain type="primary" :disabled="countdown > 0 || sending" @click="onSendCode">
              {{ countdown > 0 ? `${countdown}s 后重发` : '获取验证码' }}
            </van-button>
          </template>
        </van-field>
      </template>

      <template v-else-if="mode === 'login' && loginMethod === 'password'">
        <van-field
          v-model="passwordForm.phone"
          label="手机号"
          type="tel"
          maxlength="11"
          placeholder="11 位手机号"
          clearable
        />
        <van-field
          v-model="passwordForm.password"
          label="登录密码"
          type="password"
          maxlength="20"
          placeholder="注册后在安全中心设置"
        />
        <p class="login__hint">没设过密码？先用验证码登录，之后在「我的 - 安全中心」设置</p>
        <button type="button" class="login__link" @click="openReset">忘记登录密码？用短信验证码重置</button>
      </template>

      <template v-else>
        <van-field
          v-model="form.phone"
          label="手机号"
          type="tel"
          maxlength="11"
          placeholder="11 位手机号"
          clearable
        />
        <van-field
          v-model="form.code"
          label="验证码"
          type="digit"
          maxlength="6"
          placeholder="6 位验证码"
        >
          <template #button>
            <van-button size="small" plain type="primary" :disabled="countdown > 0 || sending" @click="onSendCode">
              {{ countdown > 0 ? `${countdown}s 后重发` : '获取验证码' }}
            </van-button>
          </template>
        </van-field>
        <van-field
          v-model="form.nickname"
          label="昵称"
          maxlength="32"
          placeholder="可不填，系统随机生成"
        />
      </template>

      <div class="login__submit">
        <van-button type="primary" block round :loading="submitting" @click="onSubmit">
          {{ submitText }}
        </van-button>
      </div>
    </div>

    <!-- 第二步：管理端表单 -->
    <div v-else class="login__panel card">
      <div class="login__role-bar">
        <span class="login__role-tag login__role-tag--admin">管理端登录</span>
        <button type="button" class="login__role-switch" @click="backToRoles">切换身份</button>
      </div>

      <van-field
        v-model="adminForm.username"
        label="后台账号"
        maxlength="32"
        placeholder="管理员账号"
        clearable
      />
      <van-field
        v-model="adminForm.password"
        label="后台密码"
        type="password"
        maxlength="32"
        placeholder="管理员密码"
      />

      <div class="login__submit">
        <van-button type="primary" block round :loading="submitting" @click="onAdminSubmit">
          进入管理后台
        </van-button>
      </div>
    </div>

    <!-- 忘记密码：手机号 + 短信验证码重置，不需要先登录 -->
    <van-popup v-model:show="resetVisible" position="bottom" round :style="{ padding: '20px 16px 26px' }">
      <div class="login__reset-title">重置登录密码</div>
      <p class="login__hint">用注册时的手机号收码，重置后可直接用新密码登录</p>
      <van-field
        v-model="resetPwd.phone"
        label="手机号"
        type="tel"
        maxlength="11"
        placeholder="注册时的手机号"
        clearable
      />
      <van-field
        v-model="resetPwd.code"
        label="验证码"
        type="digit"
        maxlength="6"
        placeholder="6 位验证码"
      >
        <template #button>
          <van-button
            size="small"
            plain
            type="primary"
            :disabled="resetCountdown > 0 || resetSending"
            @click="onResetSendCode"
          >
            {{ resetCountdown > 0 ? `${resetCountdown}s 后重发` : '获取验证码' }}
          </van-button>
        </template>
      </van-field>
      <van-field
        v-model="resetPwd.newPassword"
        label="新密码"
        type="password"
        maxlength="20"
        placeholder="6-20 位，不能是纯数字"
      />
      <div class="login__submit">
        <van-button type="primary" block round :loading="resetSubmitting" @click="onResetSubmit">
          重置密码
        </van-button>
      </div>
    </van-popup>
  </div>
</template>

<script setup>
import { computed, onUnmounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showSuccessToast, showToast } from 'vant'
import axios from 'axios'
import { register, resetLoginPassword, sendSmsCode } from '@/api/auth'
import { loginByPassword } from '@/api/auth'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()

// 从 5180 跳过来带 admin=1 直落管理端；从「切换账号/退出登录」过来带 role=user 直落用户端表单；
// 其余情况先让用户选身份
const role = ref(
  route.query.admin === '1' ? 'admin' : route.query.role === 'user' ? 'user' : ''
)
const mode = ref('login')
const loginMethod = ref('phone')
const mockMode = String(import.meta.env.VITE_MOCK).toLowerCase() === 'true'

const ADMIN_LOGIN_API = import.meta.env.VITE_ADMIN_LOGIN_API || '/admin-api/system/auth/login'
const ADMIN_BASE = (import.meta.env.VITE_ADMIN_BASE || 'http://127.0.0.1:5180').replace(/\/+$/, '')

// Mock 模式下预填体验账号，本地打开页面直接点登录即可
const form = reactive({
  phone: mockMode ? '13800000000' : '',
  code: mockMode ? '123456' : '',
  nickname: ''
})
const passwordForm = reactive({ phone: '', password: '' })
const adminForm = reactive({ username: '', password: '' })
const sending = ref(false)
const submitting = ref(false)
const countdown = ref(0)
let timer = null

// 忘记密码弹窗
const resetVisible = ref(false)
const resetSending = ref(false)
const resetSubmitting = ref(false)
const resetCountdown = ref(0)
const resetPwd = reactive({ phone: '', code: '', newPassword: '' })
let resetTimer = null

const usePassword = computed(() => mode.value === 'login' && loginMethod.value === 'password')
const submitText = computed(() => {
  if (mode.value === 'register') return '注册并登录'
  if (usePassword.value) return '密码登录'
  return '登录'
})

function pickRole(next) {
  role.value = next
  resetForm()
}

function backToRoles() {
  role.value = ''
  resetForm()
}

function resetForm() {
  form.code = ''
  form.nickname = ''
  passwordForm.password = ''
  adminForm.password = ''
}

function switchMethod(method) {
  if (loginMethod.value === method) return
  loginMethod.value = method
  resetForm()
}

function validPhone(phone) {
  return /^1\d{10}$/.test(phone)
}

function startPhoneCountdown() {
  countdown.value = 60
  clearInterval(timer)
  timer = setInterval(() => {
    countdown.value -= 1
    if (countdown.value <= 0) clearInterval(timer)
  }, 1000)
}

async function onSendCode() {
  if (!validPhone(form.phone)) {
    showToast('请输入正确的手机号')
    return
  }
  sending.value = true
  try {
    const data = await sendSmsCode(form.phone)
    if (data === true || data?.sent) {
      showSuccessToast('验证码已发送')
      startPhoneCountdown()
    } else {
      showToast('验证码发送失败，请稍后重试')
    }
  } catch (e) {
    showToast(e.message)
  } finally {
    sending.value = false
  }
}

function finishLogin(message) {
  showSuccessToast(message)
  const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/plaza'
  router.replace(redirect)
}

async function onPasswordSubmit() {
  if (!validPhone(passwordForm.phone)) {
    showToast('请输入正确的手机号')
    return
  }
  if (!passwordForm.password) {
    showToast('请输入登录密码')
    return
  }
  submitting.value = true
  try {
    const data = await loginByPassword({
      phone: passwordForm.phone,
      password: passwordForm.password
    })
    await userStore.applyLogin(data)
    finishLogin('登录成功')
  } catch (e) {
    showToast(e.code === 1001010 ? '这个账号还没设置登录密码，请用验证码登录' : e.message)
  } finally {
    submitting.value = false
  }
}

/** 管理端回跳目标：只取路径，防止被塞外部地址 */
function resolveAdminRedirect() {
  const raw = typeof route.query.redirect === 'string' ? route.query.redirect : ''
  if (!raw) return '/dashboard'
  if (/^https?:\/\//i.test(raw)) {
    try {
      const url = new URL(raw)
      return `${url.pathname}${url.search}${url.hash}` || '/dashboard'
    } catch {
      return '/dashboard'
    }
  }
  return raw.startsWith('/') ? raw : '/dashboard'
}

async function onAdminSubmit() {
  if (!adminForm.username.trim()) {
    showToast('请输入后台账号')
    return
  }
  if (!adminForm.password) {
    showToast('请输入后台密码')
    return
  }
  submitting.value = true
  try {
    const { data } = await axios.post(
      ADMIN_LOGIN_API,
      { username: adminForm.username.trim(), password: adminForm.password },
      {
        headers: {
          'Content-Type': 'application/json',
          'tenant-id': String(import.meta.env.VITE_TENANT_ID || '1')
        }
      }
    )
    const body = data || {}
    if (Number(body.code) !== 0 || !body.data?.accessToken) {
      throw new Error(body.msg || '后台账号或密码不正确')
    }
    const target = resolveAdminRedirect()
    window.location.replace(
      `${ADMIN_BASE}/auth-callback?token=${encodeURIComponent(body.data.accessToken)}&redirect=${encodeURIComponent(target)}`
    )
  } catch (e) {
    showToast(e?.response?.data?.msg || e.message || '登录失败')
  } finally {
    submitting.value = false
  }
}

function openReset() {
  resetPwd.phone = passwordForm.phone || form.phone || ''
  resetPwd.code = ''
  resetPwd.newPassword = ''
  resetVisible.value = true
}

async function onResetSendCode() {
  if (!validPhone(resetPwd.phone)) {
    showToast('请输入正确的手机号')
    return
  }
  resetSending.value = true
  try {
    const data = await sendSmsCode(resetPwd.phone)
    if (data === true || data?.sent) {
      showSuccessToast('验证码已发送')
      resetCountdown.value = 60
      clearInterval(resetTimer)
      resetTimer = setInterval(() => {
        resetCountdown.value -= 1
        if (resetCountdown.value <= 0) clearInterval(resetTimer)
      }, 1000)
    } else {
      showToast('验证码发送失败，请稍后重试')
    }
  } catch (e) {
    showToast(e.message)
  } finally {
    resetSending.value = false
  }
}

async function onResetSubmit() {
  if (!validPhone(resetPwd.phone)) {
    showToast('请输入正确的手机号')
    return
  }
  if (!/^\d{6}$/.test(resetPwd.code)) {
    showToast('请输入 6 位验证码')
    return
  }
  if (resetPwd.newPassword.length < 6 || resetPwd.newPassword.length > 20) {
    showToast('新密码要 6-20 位')
    return
  }
  if (/^\d+$/.test(resetPwd.newPassword)) {
    showToast('新密码不能是纯数字（纯数字留给支付密码）')
    return
  }
  resetSubmitting.value = true
  try {
    await resetLoginPassword({
      phone: resetPwd.phone,
      code: resetPwd.code,
      newPassword: resetPwd.newPassword
    })
    resetVisible.value = false
    showSuccessToast('密码已重置，请用新密码登录')
    // 顺手把手机号带进密码登录表单，省得再输一遍
    loginMethod.value = 'password'
    passwordForm.phone = resetPwd.phone
    passwordForm.password = ''
  } catch (e) {
    showToast(e.message)
  } finally {
    resetSubmitting.value = false
  }
}

async function onSubmit() {
  if (usePassword.value) {
    await onPasswordSubmit()
    return
  }
  if (!validPhone(form.phone)) {
    showToast('请输入正确的手机号')
    return
  }
  if (!/^\d{6}$/.test(form.code)) {
    showToast('请输入 6 位验证码')
    return
  }
  submitting.value = true
  try {
    if (mode.value === 'register') {
      await register({ phone: form.phone, code: form.code, nickname: form.nickname || undefined })
    }
    await userStore.login({ phone: form.phone, code: form.code })
    finishLogin(mode.value === 'register' ? '注册成功' : '登录成功')
  } catch (e) {
    // 1001001 = 后端「用户不存在」：新手机号直接登录会撞这个码，
    // 这时自动切到「注册」并把刚发的验证码带过去，用户不用重新发一遍。
    if (e.code === 1001001 && mode.value === 'login') {
      const keepCode = form.code
      mode.value = 'register'
      form.code = keepCode
      form.nickname = ''
      showToast('这个手机号还没注册，已切到「注册」：昵称可不填，点「注册并登录」即可')
      return
    }
    showToast(e.message)
  } finally {
    submitting.value = false
  }
}

onUnmounted(() => {
  clearInterval(timer)
  clearInterval(resetTimer)
})
</script>

<style scoped>
.login {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  justify-content: center;
  /* 宽屏下把内容压在 660 宽居中，背景仍然铺满整屏 */
  padding: 24px max(20px, calc((100% - 660px) / 2)) 40px;
}

.login__brand {
  padding: 0 0 22px;
  text-align: center;
}

.login__mark {
  width: 58px;
  height: 58px;
  margin: 0 auto 12px;
  border-radius: 18px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(135deg, #ff9a6b, #ff5a1f);
  color: #fff;
  font-size: 24px;
  font-weight: 800;
  box-shadow: 0 12px 24px rgba(255, 90, 31, 0.24);
}

.login__logo {
  font-size: 32px;
  font-weight: 700;
  letter-spacing: 5px;
  color: var(--mida-primary-deep);
}

.login__tagline {
  margin: 6px 0 0;
  font-size: 13px;
  color: var(--mida-text-weak);
}

.login__panel {
  padding-top: 4px;
  width: 100%;
  min-width: 0;
}

/* 身份选择 */
.login__roles {
  padding: 22px 18px 14px;
}

.login__roles-title {
  margin-bottom: 14px;
  font-size: 16px;
  font-weight: 700;
  color: var(--mida-text);
}

.role-card {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 15px 15px;
  margin-bottom: 12px;
  border: 1px solid rgba(255, 90, 31, 0.16);
  border-radius: 16px;
  background: #fff7f2;
  text-align: left;
  transition: transform 0.15s ease, box-shadow 0.15s ease;
}

.role-card:active {
  transform: scale(0.99);
}

.role-card:hover {
  box-shadow: 0 8px 20px rgba(255, 90, 31, 0.12);
}

.login__roles .role-card:last-child {
  margin-bottom: 0;
}

.role-card--admin {
  border-color: rgba(31, 41, 55, 0.12);
  background: #f6f7f9;
}

.role-card__icon {
  flex: 0 0 auto;
  width: 42px;
  height: 42px;
  border-radius: 13px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(135deg, #ff9a6b, #ff5a1f);
  color: #fff;
  font-size: 17px;
  font-weight: 800;
}

.role-card__icon--admin {
  background: linear-gradient(135deg, #4b5563, #1f2937);
}

.role-card__body {
  flex: 1 1 auto;
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
}

.role-card__name {
  font-size: 15px;
  font-weight: 600;
  color: var(--mida-text);
}

.role-card__desc {
  font-size: 11px;
  line-height: 1.4;
  color: var(--mida-text-weak);
}

.role-card__arrow {
  flex: 0 0 auto;
  color: var(--mida-text-weak);
  font-size: 14px;
}

/* 选完身份后的顶部条 */
.login__role-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 16px 2px;
}

.login__role-tag {
  font-size: 12px;
  font-weight: 600;
  color: #ff5a1f;
  background: #fff1e8;
  border-radius: 999px;
  padding: 4px 10px;
}

.login__role-tag--admin {
  color: #1f2937;
  background: #eef0f3;
}

.login__role-switch {
  border: 0;
  background: transparent;
  color: var(--mida-text-weak);
  font-size: 12px;
  text-decoration: underline;
}

.login__methods {
  display: flex;
  gap: 8px;
  padding: 14px 16px 2px;
}

.login__method {
  border: 0;
  background: #f5f5f5;
  color: #7a7a7a;
  padding: 7px 14px;
  border-radius: 999px;
  font-size: 12px;
  line-height: 1.2;
}

.login__method--active {
  background: #fff1e8;
  color: #ff5a1f;
  font-weight: 600;
}

.login__submit {
  padding: 16px 4px 4px;
}

.login__hint {
  margin: 8px 4px 0;
  font-size: 12px;
  line-height: 1.5;
  color: var(--mida-text-weak);
}


.login__link {
  border: 0;
  background: transparent;
  padding: 10px 4px 0;
  color: #ff5a1f;
  font-size: 12px;
  text-decoration: underline;
}

.login__reset-title {
  font-size: 16px;
  font-weight: 700;
  color: var(--mida-text);
}

/* 桌面/平板上卡片更饱满一点，手机上维持原有密度 */
@media (min-width: 760px) {
  .login__brand {
    padding-bottom: 30px;
  }

  .login__mark {
    width: 74px;
    height: 74px;
    border-radius: 22px;
    font-size: 30px;
    margin-bottom: 16px;
  }

  .login__logo {
    font-size: 40px;
  }

  .login__tagline {
    margin-top: 9px;
    font-size: 15px;
  }

  .login__panel {
    padding: 24px 26px;
    border-radius: 20px;
  }

  .login__roles {
    padding: 26px 26px 22px;
  }

  .login__roles-title {
    margin-bottom: 18px;
    font-size: 18px;
  }

  .role-card {
    padding: 22px 22px;
    margin-bottom: 16px;
    border-radius: 20px;
    gap: 16px;
  }

  .role-card__icon {
    width: 58px;
    height: 58px;
    border-radius: 18px;
    font-size: 22px;
  }

  .role-card__name {
    font-size: 17px;
  }

  .role-card__desc {
    font-size: 13px;
  }

  .role-card__arrow {
    font-size: 17px;
  }

  .login__role-bar {
    padding: 2px 4px 8px;
  }

  .login__role-tag {
    font-size: 13px;
    padding: 5px 12px;
  }

  .login__role-switch {
    font-size: 13px;
  }

  .login__panel :deep(.van-cell) {
    padding: 17px 2px;
  }

  .login__panel :deep(.van-field__label) {
    font-size: 16px;
  }

  .login__panel :deep(.van-field__control) {
    font-size: 16px;
  }

  .login__panel :deep(.van-tab) {
    font-size: 15px;
  }

  .login__methods {
    margin: 16px 4px 8px;
  }

  .login__method {
    font-size: 14px;
    padding: 8px 18px;
  }

  .login__submit {
    padding: 20px 4px 6px;
  }

  .login__submit :deep(.van-button) {
    height: 52px;
    font-size: 16px;
  }

  .login__hint,
  .login__link {
    font-size: 13px;
  }

  .login__reset-title {
    font-size: 18px;
  }
}
</style>
