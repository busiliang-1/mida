<template>
  <div class="login-page">
    <div class="login-card">
      <div class="login-brand">
        <div class="login-brand-mark">搭</div>
        <div>
          <div class="login-brand-name">觅搭</div>
          <div class="login-brand-sub">校园搭子 · 运营管理后台</div>
        </div>
      </div>

      <div class="login-title">管理员登录</div>
      <div class="login-desc">认证审核、内容审核、举报处置、用户风控与运营配置，一个入口处理。</div>

      <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @keyup.enter="submit">
        <el-form-item label="账号" prop="username">
          <el-input v-model="form.username" size="large" placeholder="请输入后台账号" :prefix-icon="User" autocomplete="username" />
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input
            v-model="form.password"
            size="large"
            type="password"
            show-password
            placeholder="请输入后台密码"
            :prefix-icon="Lock"
            autocomplete="current-password"
          />
        </el-form-item>
        <el-button class="login-submit" type="primary" size="large" :loading="loading" @click="submit">
          进入后台
        </el-button>
      </el-form>

      <el-alert v-if="error" class="login-error" :title="error" type="error" show-icon :closable="false" />

      <div class="login-tip">
        本地联调账号：<strong>admin / admin123</strong><br />
        登录走 <span class="mono">POST /admin-api/system/auth/login</span>，租户 <span class="mono">1</span>。
      </div>
    </div>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { User, Lock } from '@element-plus/icons-vue'
import { getPermissionInfo, login } from '@/api/admin'
import { setProfile, setToken } from '@/utils/auth'

const route = useRoute()
const router = useRouter()
const formRef = ref()
const loading = ref(false)
const error = ref('')
const form = reactive({ username: 'admin', password: 'admin123' })
const rules = {
  username: [{ required: true, message: '请输入账号', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

async function submit() {
  if (loading.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  loading.value = true
  error.value = ''
  try {
    const data = await login({ username: form.username.trim(), password: form.password })
    setToken(data.accessToken)
    try {
      const info = await getPermissionInfo()
      setProfile({
        userId: info?.user?.id,
        nickname: info?.user?.nickname || '管理员',
        username: info?.user?.username || form.username
      })
    } catch {
      setProfile({ nickname: '管理员', username: form.username })
    }
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/dashboard'
    router.replace(redirect)
  } catch (e) {
    error.value = e?.message || '登录失败，请检查账号密码和后端服务'
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login-submit {
  width: 100%;
  margin-top: 4px;
}
</style>
