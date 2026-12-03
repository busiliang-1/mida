<template>
  <div class="page">
    <div class="panel">
      <div class="panel-head">
        <div>
          <div class="panel-title">个人设置</div>
          <div class="panel-sub">改这里的昵称，顶栏显示就会跟着变；密码改完下次登录用新的。</div>
        </div>
      </div>

      <el-form :model="profileForm" label-width="90px" class="settings-form" v-loading="loading">
        <el-form-item label="登录账号">
          <el-input :model-value="account.username" disabled />
        </el-form-item>
        <el-form-item label="昵称">
          <el-input v-model="profileForm.nickname" maxlength="32" show-word-limit placeholder="后台顶栏显示的名字" />
        </el-form-item>
        <el-form-item label="邮箱">
          <el-input v-model="profileForm.email" placeholder="可不填" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="savingProfile" @click="onSaveProfile">保存资料</el-button>
        </el-form-item>
      </el-form>
    </div>

    <div class="panel">
      <div class="panel-head">
        <div>
          <div class="panel-title">修改登录密码</div>
          <div class="panel-sub">至少 4 位；改完当前登录不会掉线，下次登录用新密码。</div>
        </div>
      </div>

      <el-form :model="pwdForm" label-width="90px" class="settings-form">
        <el-form-item label="原密码">
          <el-input v-model="pwdForm.oldPassword" type="password" show-password placeholder="当前登录密码" />
        </el-form-item>
        <el-form-item label="新密码">
          <el-input v-model="pwdForm.newPassword" type="password" show-password placeholder="4-20 位" />
        </el-form-item>
        <el-form-item label="确认新密码">
          <el-input v-model="pwdForm.confirmPassword" type="password" show-password placeholder="再输一遍" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="savingPwd" @click="onSavePassword">修改密码</el-button>
        </el-form-item>
      </el-form>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { getAdminProfile, updateAdminPassword, updateAdminProfile } from '@/api/admin'
import { getProfile, setProfile } from '@/utils/auth'

const loading = ref(false)
const savingProfile = ref(false)
const savingPwd = ref(false)

const account = computed(() => getProfile() || {})
const profileForm = reactive({ nickname: '', email: '' })
const pwdForm = reactive({ oldPassword: '', newPassword: '', confirmPassword: '' })

async function load() {
  loading.value = true
  try {
    const data = await getAdminProfile()
    profileForm.nickname = data?.nickname || account.value.nickname || ''
    profileForm.email = data?.email || ''
  } catch (e) {
    ElMessage.error(e.message || '读取个人资料失败')
  } finally {
    loading.value = false
  }
}

async function onSaveProfile() {
  if (!profileForm.nickname.trim()) {
    ElMessage.warning('昵称不能为空')
    return
  }
  savingProfile.value = true
  try {
    await updateAdminProfile({
      nickname: profileForm.nickname.trim(),
      email: profileForm.email || ''
    })
    setProfile({ ...account.value, nickname: profileForm.nickname.trim() })
    window.dispatchEvent(new Event('mida:profile-updated'))
    ElMessage.success('资料已保存，顶栏昵称已同步')
  } catch (e) {
    ElMessage.error(e.message || '保存失败')
  } finally {
    savingProfile.value = false
  }
}

async function onSavePassword() {
  if (!pwdForm.oldPassword || !pwdForm.newPassword) {
    ElMessage.warning('原密码和新密码都要填')
    return
  }
  if (pwdForm.newPassword.length < 4 || pwdForm.newPassword.length > 20) {
    ElMessage.warning('新密码要 4-20 位')
    return
  }
  if (pwdForm.newPassword !== pwdForm.confirmPassword) {
    ElMessage.warning('两次输入的新密码不一致')
    return
  }
  savingPwd.value = true
  try {
    await updateAdminPassword({
      oldPassword: pwdForm.oldPassword,
      newPassword: pwdForm.newPassword
    })
    ElMessage.success('密码已修改，下次登录用新密码')
    pwdForm.oldPassword = ''
    pwdForm.newPassword = ''
    pwdForm.confirmPassword = ''
  } catch (e) {
    ElMessage.error(e.message || '修改失败')
  } finally {
    savingPwd.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.settings-form {
  max-width: 520px;
  padding: 4px 4px 0;
}
</style>
