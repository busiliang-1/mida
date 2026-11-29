<template>
  <div class="page auth-page">
    <van-nav-bar title="认证中心" left-arrow fixed placeholder @click-left="router.back()" />

    <div class="section">
      <div class="card profile">
        <div class="profile__main">
          <UserAvatar :src="profile?.avatarUrl || ''" :name="profile?.nickname || '觅'" :size="48" />
          <div class="profile__info">
            <div class="profile__name">
              <span>{{ profile?.nickname || '未登录' }}</span>
              <van-icon name="edit" class="profile__edit" @click="router.push('/profile/edit')" />
            </div>
            <van-tag type="primary" plain>{{ levelText }}</van-tag>
          </div>
        </div>
        <div class="profile__benefits">
          <div v-if="benefitItems.length === 0" class="muted">暂无生效权益</div>
          <van-tag v-for="item in benefitItems" :key="item.key" type="warning" plain class="profile__benefit">
            {{ item.key }}：{{ item.value }}
          </van-tag>
        </div>
      </div>
    </div>

    <div class="section">
      <div class="card">
        <div class="card__title">提交认证</div>
        <van-tabs v-model:active="authType" shrink>
          <van-tab title="实名认证 → L2" :name="1" />
          <van-tab title="学生认证 → L3" :name="2" />
        </van-tabs>

        <template v-if="authType === 1">
          <van-field v-model="realNameForm.realName" label="姓名" maxlength="32" placeholder="与身份证一致" />
          <van-field v-model="realNameForm.idCard" label="身份证号" maxlength="18" placeholder="18 位身份证号" />
        </template>
        <template v-else>
          <van-field
            v-model="schoolForm.reportNo"
            label="学籍报告编号"
            maxlength="64"
            placeholder="学信网学籍报告编号，全局唯一"
          />
        </template>

        <div class="auth-page__submit">
          <van-button type="primary" block round :loading="submitting" @click="onSubmit">
            提交认证
          </van-button>
        </div>
        <p class="muted">提交后仅保存材料摘要，不上传证件原件；L3 走人工审核。</p>
      </div>
    </div>

    <div v-if="lastRecord" class="section">
      <div class="card">
        <div class="card__title">认证进度</div>
        <van-cell title="记录编号" :value="lastRecord.recordId" />
        <van-cell title="审核结果" :value="verifyResultText" />
        <van-cell title="当前等级" :value="levelText" />
        <van-cell v-if="lastRecord.expireAt" title="结论有效期" :value="formatTime(lastRecord.expireAt)" />
        <div class="auth-page__refresh">
          <van-button size="small" plain type="primary" :loading="checking" @click="onCheck">
            刷新进度
          </van-button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showSuccessToast, showToast } from 'vant'
import UserAvatar from '@/components/UserAvatar.vue'
import { getVerification, submitVerification } from '@/api/auth'
import { useUserStore } from '@/stores/user'
import { AUTH_LEVEL, label as enumLabel } from '@/constants/enums'

const router = useRouter()
const userStore = useUserStore()

const authType = ref(1)
const submitting = ref(false)
const checking = ref(false)
const realNameForm = reactive({ realName: '', idCard: '' })
const schoolForm = reactive({ reportNo: '' })
const lastRecord = ref(null)

const profile = computed(() => userStore.profile)
const levelText = computed(() => enumLabel(AUTH_LEVEL, userStore.authLevel))
const benefitItems = computed(() => {
  const benefits = profile.value?.benefits || {}
  return Object.entries(benefits).map(([key, value]) => ({ key, value }))
})
const verifyResultText = computed(() => {
  const map = { 1: '已通过', 2: '未通过', 3: '待人工审核' }
  return map[Number(lastRecord.value?.verifyResult)] || '—'
})

function formatTime(value) {
  return value ? String(value).replace('T', ' ').slice(0, 16) : ''
}

async function sha256(text) {
  if (window.crypto?.subtle) {
    const buffer = await window.crypto.subtle.digest('SHA-256', new TextEncoder().encode(text))
    return Array.from(new Uint8Array(buffer))
      .map((byte) => byte.toString(16).padStart(2, '0'))
      .join('')
  }
  let seed = 0
  for (let i = 0; i < text.length; i += 1) seed = (seed * 31 + text.charCodeAt(i)) >>> 0
  return Array.from({ length: 8 }, () => seed.toString(16).padStart(8, '0')).join('')
}

function validate() {
  if (authType.value === 1) {
    if (!/^\s*\S+\s*$/.test(realNameForm.realName)) {
      showToast('请填写姓名')
      return false
    }
    if (!/^\d{17}(\d|X|x)$/.test(realNameForm.idCard)) {
      showToast('身份证号格式不正确')
      return false
    }
    return true
  }
  if (!schoolForm.reportNo.trim()) {
    showToast('请填写学籍报告编号')
    return false
  }
  return true
}

async function onSubmit() {
  if (!validate()) return
  submitting.value = true
  try {
    const payload =
      authType.value === 1
        ? {
            authType: 1,
            realName: realNameForm.realName.trim(),
            idCard: realNameForm.idCard.toUpperCase(),
            materialDigest: await sha256(`${realNameForm.realName}${realNameForm.idCard}`)
          }
        : {
            authType: 2,
            reportNo: schoolForm.reportNo.trim(),
            materialDigest: await sha256(schoolForm.reportNo.trim())
          }
    const data = await submitVerification(payload)
    lastRecord.value = { ...data }
    showSuccessToast(verifyResultText.value)
    await userStore.fetchProfile(true)
  } catch (e) {
    showToast(e.message)
  } finally {
    submitting.value = false
  }
}

async function onCheck() {
  if (!lastRecord.value?.recordId) return
  checking.value = true
  try {
    const data = await getVerification(lastRecord.value.recordId)
    lastRecord.value = { ...lastRecord.value, ...data }
    showToast(`当前进度：${verifyResultText.value}`)
    await userStore.fetchProfile(true)
  } catch (e) {
    showToast(e.message)
  } finally {
    checking.value = false
  }
}

onMounted(() => {
  userStore.fetchProfile().catch(() => {})
})
</script>

<style scoped>
.profile__main {
  display: flex;
  align-items: center;
  gap: 12px;
}

.profile__name {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 16px;
  font-weight: 600;
  margin-bottom: 4px;
}

.profile__edit {
  color: var(--mida-primary);
  font-size: 16px;
  padding: 2px;
}

.profile__benefits {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 12px;
}

.profile__benefit {
  margin: 0;
}

.card__title {
  font-size: 15px;
  font-weight: 600;
  margin-bottom: 8px;
}

.auth-page__submit {
  padding: 14px 0 4px;
}

.auth-page__refresh {
  padding-top: 10px;
  text-align: right;
}
</style>
