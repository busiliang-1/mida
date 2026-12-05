<template>
  <div class="page profile-page">
    <van-nav-bar title="我的" fixed placeholder>
      <template #right>
        <span class="profile__auth-link" @click="router.push('/auth')">{{ levelShort }}</span>
      </template>
    </van-nav-bar>

    <div class="profile-hero-wrap">
      <div class="profile-hero">
        <span class="profile-hero__orb profile-hero__orb--one" />
        <span class="profile-hero__orb profile-hero__orb--two" />

        <div class="profile-hero__main" @click="router.push(selfHomepagePath)">
          <UserAvatar
            class="profile-hero__avatar"
            :src="profile?.avatarUrl || ''"
            :name="profile?.nickname || '觅搭'"
            :size="64"
          />
          <div class="profile-hero__info">
            <div class="profile-hero__name-row">
              <span class="profile-hero__nickname">{{ profile?.nickname || '未登录' }}</span>
              <span class="profile-hero__edit" @click.stop="goEdit">
                <van-icon name="edit" />
              </span>
            </div>
            <div class="profile-hero__signature">
              {{ profile?.signature || '还没有写签名，点铅笔补一句，让搭子先认识你。' }}
            </div>
          </div>
        </div>

        <div class="profile-hero__stats">
          <div class="profile-hero__stat" @click="router.push('/auth')">
            <strong>{{ levelShort }}</strong>
            <span>认证等级</span>
          </div>
          <div class="profile-hero__stat" @click="router.push('/credit')">
            <strong>{{ creditText }}</strong>
            <span class="profile-hero__stat-label">信用分 · 详情</span>
          </div>
          <div class="profile-hero__stat" @click="router.push('/membership')">
            <strong>{{ memberDaysText }}</strong>
            <span>{{ memberDaysCaption }}</span>
          </div>
        </div>
      </div>
    </div>

    <!-- 账号信息：看得到自己是谁、哪个号进来的，手机号能在这里换 -->
    <div class="profile-account">
      <div class="profile-account__row">
        <span class="profile-account__label">登录手机号</span>
        <span class="profile-account__value">{{ phoneText }}</span>
        <button
          v-if="profile?.phoneFull"
          type="button"
          class="profile-account__eye"
          :aria-label="phoneRevealed ? '隐藏完整手机号' : '查看完整手机号'"
          @click="phoneRevealed = !phoneRevealed"
        >
          <van-icon :name="phoneRevealed ? 'eye-o' : 'closed-eye'" size="16" />
        </button>
        <button type="button" class="profile-account__action" @click="openChangePhone">更换</button>
      </div>
      <div class="profile-account__row">
        <span class="profile-account__label">用户 ID</span>
        <span class="profile-account__value profile-account__value--mono">{{ userStore.userId || '—' }}</span>
        <button type="button" class="profile-account__action" @click="copyUserId">复制</button>
      </div>
    </div>

    <div class="profile-quick">
      <div
        v-for="action in quickActions"
        :key="action.key"
        class="profile-quick__item"
        @click="action.run()"
      >
        <span class="profile-quick__icon" :style="{ background: action.background, color: action.color }">
          <van-icon :name="action.icon" />
        </span>
        <span>{{ action.label }}</span>
      </div>
    </div>

    <div class="profile-cells">
      <van-cell-group inset title="我的内容">
        <van-cell title="我的需求" value="含审核中 / 已关闭" icon="orders-o" is-link to="/my-demands" />
        <van-cell title="搭子动态" value="同城信息流" icon="notes-o" is-link to="/feed" />
        <van-cell title="二手交易" value="逛市场" icon="shop-o" is-link to="/market" />
        <van-cell title="我的二手订单" value="买到的 / 卖出的" icon="orders-o" is-link to="/market/orders?tab=buy" />
        <van-cell title="我的搭子" value="已互相关注" icon="friends-o" is-link to="/friends" />
      <van-cell title="我的关注" value="我关注的人" icon="like-o" is-link to="/follows?tab=following" />
      <van-cell title="我的粉丝" value="关注我的人" icon="friends-o" is-link to="/follows?tab=followers" />
      </van-cell-group>
    </div>

    <div class="profile-cells">
      <van-cell-group inset title="账户与记录">
        <van-cell title="认证中心" :value="levelText" icon="shield-o" is-link to="/auth" />
        <van-cell
          title="信用分"
          :value="`${creditText} 分 · 查看详情`"
          icon="star-o"
          is-link
          to="/credit"
        />
        <van-cell title="安全中心" value="登录密码 / 支付密码 / 黑名单" icon="lock" is-link to="/security" />
        <van-cell title="钱包与转账" value="余额、额度" icon="gold-coin-o" is-link to="/wallet" />
        <van-cell title="费用分摊" value="成团后 AA" icon="balance-pay" is-link to="/split" />
        <van-cell title="增值服务" value="置顶 / 曝光" icon="upgrade" is-link to="/value-added" />
        <van-cell title="转账记录" icon="balance-list-o" is-link to="/transfers" />
      <van-cell title="支付记录" value="会员 / 二手 / 充值" icon="orders-o" is-link to="/payments" />
      </van-cell-group>
    </div>

    <div class="profile-cells">
      <van-cell-group inset>
        <van-cell
          title="切换账号"
          value="登录其他账号"
          icon="exchange"
          is-link
          @click="onSwitchAccount"
        />
        <van-cell title="退出登录" icon="revoke" class="profile__logout" @click="onLogout" />
      </van-cell-group>
    </div>

    <p class="profile-page__footer">觅搭 · 找搭子，从一场具体的活动开始</p>

    <!-- 更换手机号：验证码发到新号，收到就换绑 -->
    <van-popup v-model:show="phoneVisible" position="bottom" round :style="{ padding: '18px 16px 22px' }">
      <div class="phone-pop__title">更换登录手机号</div>
      <p class="phone-pop__tip">验证码会发到新手机号上，换绑后旧号立即失效，密码不用重设。</p>
      <van-field
        v-model="phoneForm.newPhone"
        label="新手机号"
        type="tel"
        maxlength="11"
        placeholder="11 位手机号"
        clearable
      />
      <van-field
        v-model="phoneForm.code"
        label="验证码"
        type="digit"
        maxlength="6"
        placeholder="6 位验证码"
      >
        <template #button>
          <van-button size="small" plain type="primary" :disabled="phoneCountdown > 0 || phoneSending" @click="onSendPhoneCode">
            {{ phoneCountdown > 0 ? `${phoneCountdown}s 后重发` : '获取验证码' }}
          </van-button>
        </template>
      </van-field>
      <div class="phone-pop__actions">
        <van-button block round plain @click="phoneVisible = false">取消</van-button>
        <van-button block round type="primary" :loading="phoneSubmitting" @click="submitChangePhone">确认更换</van-button>
      </div>
    </van-popup>

    <TabBar />
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showConfirmDialog, showToast } from 'vant'
import TabBar from '@/components/TabBar.vue'
import UserAvatar from '@/components/UserAvatar.vue'
import { useUserStore } from '@/stores/user'
import { getMembership } from '@/api/membership'
import { changePhone, sendSmsCode } from '@/api/auth'
import { memberDaysLeft } from '@/constants/membership'
import { AUTH_LEVEL, label as enumLabel } from '@/constants/enums'

const router = useRouter()
const userStore = useUserStore()
const membership = ref(null)

// 换手机号弹窗
const phoneVisible = ref(false)
const phoneSending = ref(false)
const phoneSubmitting = ref(false)
const phoneCountdown = ref(0)
const phoneForm = reactive({ newPhone: '', code: '' })
const phoneRevealed = ref(false)
let phoneTimer = null

const profile = computed(() => userStore.profile)
// 默认只显示 187****5890，点眼睛才显示本人完整号码（后端 phoneFull 只回给自己）
const phoneText = computed(() => {
  const masked = profile.value?.phone || ''
  const full = profile.value?.phoneFull || ''
  if (phoneRevealed.value && full) return full
  return masked || '未绑定'
})
const selfHomepagePath = computed(() => (userStore.userId ? `/user/${userStore.userId}` : '/profile'))
const levelText = computed(() => enumLabel(AUTH_LEVEL, userStore.authLevel))
const levelShort = computed(() => `L${Number(userStore.authLevel || 1)}`)
const creditText = computed(() => profile.value?.creditScore || '—')
const isMember = computed(() => (
  Number(membership.value?.status) === 1 && memberDaysLeft(membership.value?.expireAt) > 0
))
const memberDaysText = computed(() => (
  isMember.value ? `${memberDaysLeft(membership.value?.expireAt)}天` : '未开通'
))
const memberDaysCaption = computed(() => (isMember.value ? '会员剩余' : '会员状态'))

const quickActions = [
  {
    key: 'publish',
    label: '发需求',
    icon: 'edit',
    background: '#fff0e8',
    color: '#f4511e',
    run: () => router.push('/publish')
  },
  {
    key: 'sell',
    label: '卖闲置',
    icon: 'shop-o',
    background: '#eaf7fb',
    color: '#0b7f9c',
    run: () => router.push('/market/publish')
  },
  {
    key: 'homepage',
    label: '我的主页',
    icon: 'user-o',
    background: '#f5efff',
    color: '#7a4bcf',
    run: () => router.push(selfHomepagePath.value)
  },
  {
    key: 'membership',
    label: '会员中心',
    icon: 'gem-o',
    background: '#fff7e6',
    color: '#b76e00',
    run: () => router.push('/membership')
  }
]

function goEdit() {
  router.push('/profile/edit')
}

function openChangePhone() {
  phoneForm.newPhone = ''
  phoneForm.code = ''
  phoneCountdown.value = 0
  phoneVisible.value = true
}

async function onSendPhoneCode() {
  const phone = String(phoneForm.newPhone || '').trim()
  if (!/^1[3-9]\d{9}$/.test(phone)) {
    showToast('先填 11 位手机号')
    return
  }
  phoneSending.value = true
  try {
    await sendSmsCode(phone)
    showToast('验证码已发送')
    phoneCountdown.value = 60
    clearInterval(phoneTimer)
    phoneTimer = setInterval(() => {
      phoneCountdown.value -= 1
      if (phoneCountdown.value <= 0) clearInterval(phoneTimer)
    }, 1000)
  } catch (e) {
    // 错误提示由请求层统一处理
  } finally {
    phoneSending.value = false
  }
}

async function submitChangePhone() {
  const phone = String(phoneForm.newPhone || '').trim()
  if (!/^1[3-9]\d{9}$/.test(phone)) {
    showToast('先填 11 位手机号')
    return
  }
  if (!phoneForm.code) {
    showToast('先填验证码')
    return
  }
  phoneSubmitting.value = true
  try {
    await changePhone({ newPhone: phone, code: phoneForm.code })
    await userStore.fetchProfile(true)
    phoneVisible.value = false
    showToast('手机号已更换')
  } catch (e) {
    // 错误提示由请求层统一处理（比如手机号已注册）
  } finally {
    phoneSubmitting.value = false
  }
}

async function copyUserId() {
  const id = String(userStore.userId || '')
  if (!id) return
  try {
    await navigator.clipboard.writeText(id)
    showToast('用户 ID 已复制')
  } catch (e) {
    // 非 HTTPS 或浏览器不支持时退回提示，不做假“已复制”
    showToast(`用户 ID：${id}`)
  }
}

async function onSwitchAccount() {
  try {
    await showConfirmDialog({
      title: '切换账号',
      message: '切换账号会退出当前账号，之后用手机号验证码登录其他账号，确定吗？'
    })
  } catch (e) {
    return
  }
  userStore.logout()
  showToast('已退出当前账号，请登录其他账号')
  // 直接落到用户端登录表单，不要再停在“选择身份”那一页
  router.replace('/login?role=user')
}

async function onLogout() {
  try {
    await showConfirmDialog({ title: '退出登录', message: '退出后需要重新用手机号验证码登录，确定吗？' })
  } catch (e) {
    return
  }
  userStore.logout()
  showToast('已退出登录')
  router.replace('/login?role=user')
}

onMounted(() => {
  userStore.fetchProfile(true).catch((e) => showToast(e.message))
  getMembership().then((data) => { membership.value = data }).catch(() => {})
})
</script>

<style scoped>
.profile__auth-link {
  font-size: 12px;
  color: var(--mida-primary);
}

.profile-hero-wrap {
  padding: 14px 16px 0;
}

.profile-hero {
  position: relative;
  padding: 18px;
  border-radius: 20px;
  background: linear-gradient(140deg, #fff5ee 0%, #ffe0cd 100%);
  box-shadow: 0 12px 30px rgba(244, 81, 30, 0.13);
}

.profile-hero__orb {
  position: absolute;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.4);
  pointer-events: none;
}

.profile-hero__orb--one {
  width: 96px;
  height: 96px;
  right: 10px;
  top: 10px;
}

.profile-hero__orb--two {
  width: 58px;
  height: 58px;
  right: 34px;
  bottom: 10px;
  background: rgba(255, 176, 137, 0.16);
}

.profile-hero__main {
  display: flex;
  align-items: flex-start;
  gap: 14px;
}

.profile-hero__avatar {
  box-shadow: 0 0 0 4px rgba(255, 255, 255, 0.78);
}

.profile-hero__info {
  flex: 1;
  min-width: 0;
  padding-top: 2px;
}

.profile-hero__name-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.profile-hero__nickname {
  font-size: 20px;
  font-weight: 700;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.profile-hero__edit {
  width: 26px;
  height: 26px;
  border-radius: 50%;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: rgba(255, 255, 255, 0.72);
  color: var(--mida-primary-deep);
  font-size: 14px;
}

.profile-hero__tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 8px;
}

.profile-hero__signature {
  margin-top: 9px;
  font-size: 12px;
  line-height: 1.55;
  color: #9a5a3c;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.profile-hero__stats {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  margin-top: 16px;
  padding: 9px 0;
  border-radius: 12px;
  background: rgba(255, 255, 255, 0.66);
}

.profile-hero__stat {
  text-align: center;
}

.profile-hero__stat + .profile-hero__stat {
  border-left: 1px solid rgba(244, 81, 30, 0.12);
}

.profile-hero__stat strong {
  display: block;
  font-size: 16px;
  line-height: 1.2;
  color: #7a3516;
}

.profile-hero__stat span {
  display: block;
  margin-top: 2px;
  font-size: 11px;
  color: #a66a4c;
}

.profile-hero__stat-label {
  white-space: nowrap;
}

.profile-hero__stat-more {
  display: inline;
  color: #d94f1c;
  opacity: 0.85;
}

.profile-hero__credit-tag {
  cursor: pointer;
}

.profile-account {
  margin: 12px 16px 0;
  padding: 4px 14px;
  border-radius: var(--mida-radius);
  background: var(--mida-card);
  border: 1px solid rgba(31, 35, 41, 0.035);
  box-shadow: var(--mida-shadow);
}

.profile-account__row {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 11px 0;
}

.profile-account__row + .profile-account__row {
  border-top: 1px solid #f4f5f7;
}

.profile-account__label {
  width: 76px;
  flex: none;
  font-size: 13px;
  color: #86909c;
}

.profile-account__value {
  flex: 1;
  min-width: 0;
  font-size: 14px;
  color: var(--mida-text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.profile-account__value--mono {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 13px;
  letter-spacing: 0.3px;
}

.profile-account__action {
  flex: none;
  border: none;
  background: #fff1e8;
  color: #e2500f;
  font-size: 12px;
  padding: 4px 10px;
  border-radius: 999px;
}

.profile-account__eye {
  flex: none;
  border: none;
  background: transparent;
  color: #86909c;
  padding: 4px 6px;
  min-width: 28px;
  min-height: 28px;
  justify-content: center;
  display: inline-flex;
  align-items: center;
}

.phone-pop__title {
  font-size: 16px;
  font-weight: 700;
  color: var(--mida-text);
}

.phone-pop__tip {
  margin: 8px 0 14px;
  font-size: 12px;
  line-height: 1.6;
  color: #86909c;
}

.phone-pop__actions {
  display: flex;
  gap: 10px;
  margin-top: 18px;
}

.profile-quick {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 4px;
  margin: 12px 16px 0;
  padding: 10px 6px;
  border-radius: var(--mida-radius);
  background: var(--mida-card);
  border: 1px solid rgba(31, 35, 41, 0.035);
  box-shadow: var(--mida-shadow);
}

.profile-quick__item {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  padding: 4px 0;
  border-radius: 10px;
  font-size: 11px;
  color: #4e5969;
}

.profile-quick__item:active {
  background: #f7f8fa;
}

.profile-quick__icon {
  width: 36px;
  height: 36px;
  border-radius: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 18px;
}

.profile-cells {
  padding: 12px 0 0;
}

.profile__logout :deep(.van-cell__title),
.profile__logout :deep(.van-cell__left-icon) {
  color: var(--mida-danger);
}

.profile-page__footer {
  margin: 22px 0 76px;
  text-align: center;
  font-size: 11px;
  color: #b0b6bf;
  letter-spacing: 0.4px;
}
</style>
