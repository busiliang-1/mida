<template>
  <div class="auth-callback">
    <div class="auth-callback__text">{{ message }}</div>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getPermissionInfo } from '@/api/admin'
import { setPermissions, setProfile, setToken } from '@/utils/auth'

const route = useRoute()
const router = useRouter()
const message = ref('正在进入管理后台…')

onMounted(async () => {
  const token = typeof route.query.token === 'string' ? route.query.token : ''
  const raw = typeof route.query.redirect === 'string' ? route.query.redirect : '/dashboard'
  if (!token) {
    message.value = '登录信息已失效，正在返回登录页…'
    router.replace('/login')
    return
  }

  setToken(token)
  try {
    const info = await getPermissionInfo()
    setPermissions(info?.permissions || [])
    setProfile({
      userId: info?.user?.id,
      nickname: info?.user?.nickname || '管理员',
      username: info?.user?.username || ''
    })
  } catch {
    setPermissions([])
    setProfile({ nickname: '管理员' })
  }

  // 只接受站内路径，避免被构造成外部跳转
  const target = raw.startsWith('/') ? raw : '/dashboard'
  router.replace(target)
})
</script>

<style scoped>
.auth-callback {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #6b7280;
  font-size: 14px;
}
</style>
