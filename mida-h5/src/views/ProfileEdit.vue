<template>
  <div class="page edit-page">
    <van-nav-bar title="编辑资料" left-arrow fixed placeholder @click-left="onBack" />

    <div class="section">
      <div class="card edit-preview">
        <UserAvatar :src="form.avatarUrl" :name="form.nickname || '未命名'" :size="64" />
        <div class="edit-preview__info">
          <div class="edit-preview__name">{{ form.nickname || '未命名' }}</div>
          <div class="muted">头像地址留空时显示昵称首字</div>
        </div>
      </div>
    </div>

    <div class="section">
      <div class="card edit-form">
        <van-field
          v-model="form.nickname"
          label="昵称"
          placeholder="1-32 个字符，必填"
          maxlength="32"
          show-word-limit
          clearable
        />
        <van-field
          v-model="form.signature"
          label="个性签名"
          type="textarea"
          rows="2"
          autosize
          maxlength="100"
          show-word-limit
          placeholder="一句话介绍自己，比如常出没的校区、想找什么搭子"
        />
        <van-field
          v-model="form.avatarUrl"
          label="头像地址"
          placeholder="https://…（选填，暂不支持本地上传）"
          clearable
        />
      </div>
      <p class="muted edit-page__tip">
        昵称与签名会显示在广场、聊天和他人名片上；头像目前只能填网络图片地址。
      </p>
    </div>

    <div class="section">
      <van-button type="primary" block round :loading="saving" :disabled="!dirty" @click="onSave">
        {{ dirty ? '保存修改' : '暂无修改' }}
      </van-button>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { onBeforeRouteLeave, useRouter } from 'vue-router'
import { showConfirmDialog, showSuccessToast, showToast } from 'vant'
import UserAvatar from '@/components/UserAvatar.vue'
import { useUserStore } from '@/stores/user'
import { validateAvatarUrl, validateNickname, validateSignature } from '@/utils/profileRules'

const router = useRouter()
const userStore = useUserStore()

const form = reactive({ nickname: '', signature: '', avatarUrl: '' })
const saving = ref(false)
const snapshot = ref('')

const current = computed(() =>
  JSON.stringify({
    nickname: form.nickname.trim(),
    signature: form.signature.trim(),
    avatarUrl: form.avatarUrl.trim()
  })
)
const dirty = computed(() => current.value !== snapshot.value)

function fill(profile) {
  form.nickname = profile?.nickname || ''
  form.signature = profile?.signature || ''
  form.avatarUrl = profile?.avatarUrl || ''
  snapshot.value = current.value
}

function validate() {
  const nickname = validateNickname(form.nickname)
  if (!nickname.ok) {
    showToast(nickname.message)
    return null
  }
  const signature = validateSignature(form.signature)
  if (!signature.ok) {
    showToast(signature.message)
    return null
  }
  const avatar = validateAvatarUrl(form.avatarUrl)
  if (!avatar.ok) {
    showToast(avatar.message)
    return null
  }
  return { nickname: nickname.value, signature: signature.value, avatarUrl: avatar.value }
}

async function onSave() {
  const payload = validate()
  if (!payload) return
  saving.value = true
  try {
    await userStore.updateProfile(payload)
    fill(userStore.profile)
    showSuccessToast('资料已更新')
    router.back()
  } catch (e) {
    showToast(e.message)
  } finally {
    saving.value = false
  }
}

async function onBack() {
  if (dirty.value) {
    try {
      await showConfirmDialog({ title: '放弃修改？', message: '昵称或签名还没保存，返回后会丢失。' })
    } catch (e) {
      return
    }
    snapshot.value = current.value
  }
  router.back()
}

onBeforeRouteLeave(() => {
  if (!dirty.value) return true
  showToast('修改未保存')
  return false
})

onMounted(async () => {
  if (userStore.profile) {
    fill(userStore.profile)
    return
  }
  try {
    await userStore.fetchProfile(true)
    fill(userStore.profile)
  } catch (e) {
    showToast(e.message)
  }
})
</script>

<style scoped>
.edit-preview {
  display: flex;
  align-items: center;
  gap: 14px;
}

.edit-preview__info {
  flex: 1;
  min-width: 0;
}

.edit-preview__name {
  font-size: 17px;
  font-weight: 600;
  margin-bottom: 4px;
}

.edit-form {
  padding: 4px 0;
}

.edit-page__tip {
  margin: 8px 2px 0;
  line-height: 1.6;
}
</style>
