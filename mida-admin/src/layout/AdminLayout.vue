<template>
  <div class="admin-shell">
    <aside class="sidebar">
      <div class="brand">
        <div class="brand-mark">搭</div>
        <div>
          <div class="brand-name">觅搭</div>
          <div class="brand-sub">运营管理后台</div>
        </div>
      </div>

      <div class="nav-label">审核中心</div>
      <nav class="nav">
        <router-link
          v-for="item in auditNav"
          :key="item.path"
          :to="item.path"
          class="nav-item"
          :class="{ active: route.path === item.path }"
        >
          <el-icon><component :is="item.icon" /></el-icon>
          <span>{{ item.label }}</span>
          <span v-if="item.badge" class="nav-badge">{{ item.badge }}</span>
        </router-link>
      </nav>

      <div class="nav-label">用户与配置</div>
      <nav class="nav">
        <router-link
          v-for="item in manageNav"
          :key="item.path"
          :to="item.path"
          class="nav-item"
          :class="{ active: route.path === item.path }"
        >
          <el-icon><component :is="item.icon" /></el-icon>
          <span>{{ item.label }}</span>
        </router-link>
      </nav>

      <div class="sidebar-foot">
        <span>A1 管理后台</span>
        <span>本地联调版</span>
      </div>
    </aside>

    <section class="main">
      <header class="topbar">
        <div>
          <div class="page-title">{{ route.meta?.title || '管理后台' }}</div>
          <div class="page-sub">西昌学院 · 觅搭运营审核台</div>
        </div>
        <div class="topbar-right">
          <el-tag effect="plain" round :type="backendOnline ? 'success' : 'danger'">
            {{ backendOnline ? '后端已连接' : '后端未连接' }}
          </el-tag>
          <el-dropdown trigger="click" @command="onCommand">
            <button class="profile-btn">
              <span class="profile-avatar">{{ initial }}</span>
              <span class="profile-name">{{ profile.nickname || '管理员' }}</span>
              <el-icon><ArrowDown /></el-icon>
            </button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="profile">个人设置</el-dropdown-item>
                <el-dropdown-item command="refresh">刷新当前页</el-dropdown-item>
                <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </header>

      <main class="content">
        <router-view v-slot="{ Component }">
          <component :is="Component" :key="route.fullPath" />
        </router-view>
      </main>
    </section>
  </div>
</template>

<script setup>
import { computed, onMounted, onUnmounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import { DataBoard, UserFilled, ChatDotRound, Warning, Setting, ArrowDown, Tickets, Goods } from '@element-plus/icons-vue'
import { clearAuth, getPermissions, setPermissions, getProfile } from '@/utils/auth'
import { getPermissionInfo, pageAuthRecords, pageDemands, pageReports } from '@/api/admin'
import { getAuditQueue } from '@/api/internal'

const route = useRoute()
const router = useRouter()
// 个人设置里改完昵称要马上反映到顶栏，所以这里是响应式对象 + 监听本地事件
const profile = reactive({ ...(getProfile() || {}) })
const badges = reactive({ auth: '', content: '', demand: '', report: '' })
const backendOnline = ref(true)
// 权限放成响应式：后台给角色补了菜单后，刷新页面就能显示新模块，不用重新登录
const perms = ref(getPermissions())
let badgeTimer = null

function syncProfile() {
  Object.assign(profile, getProfile() || {})
}

function badgeText(count, hasMore) {
  if (!count) return ''
  if (count > 99) return '99+'
  return hasMore ? `${count}+` : String(count)
}

async function loadBadges() {
  const [auth, reports, demands, audit] = await Promise.allSettled([
    pageAuthRecords({ size: 50, verifyResult: 3 }),
    pageReports({ size: 50, status: 0 }),
    pageDemands({ pageNo: 1, pageSize: 1, status: 1 }),
    getAuditQueue({ size: 50 })
  ])
  if (auth.status === 'fulfilled') {
    const list = auth.value?.list || []
    badges.auth = badgeText(list.length, auth.value?.hasMore)
  }
  if (reports.status === 'fulfilled') {
    const list = reports.value?.list || []
    badges.report = badgeText(list.length, reports.value?.hasMore)
  }
  if (demands.status === 'fulfilled') {
    badges.demand = badgeText(Number(demands.value?.total || 0), false)
  }
  if (audit.status === 'fulfilled') {
    const list = audit.value?.list || []
    badges.content = badgeText(list.length, audit.value?.hasMore)
  }
}

onMounted(() => {
  window.addEventListener('mida:profile-updated', syncProfile)
  window.addEventListener('mida-admin-backend-ok', onBackendOk)
  window.addEventListener('mida-admin-backend-down', onBackendDown)
  loadBadges()
  syncPermissions()
  badgeTimer = setInterval(loadBadges, 60000)
})
onUnmounted(() => {
  window.removeEventListener('mida:profile-updated', syncProfile)
  window.removeEventListener('mida-admin-backend-ok', onBackendOk)
  window.removeEventListener('mida-admin-backend-down', onBackendDown)
  if (badgeTimer) clearInterval(badgeTimer)
})

function onBackendOk() {
  backendOnline.value = true
}

function onBackendDown() {
  backendOnline.value = false
}

const auditNav = computed(() =>
  [
    { path: '/dashboard', label: '工作台', icon: DataBoard },
    { path: '/auth-review', label: '认证审核', icon: UserFilled, badge: badges.auth, perm: 'mate:auth-record:query' },
    { path: '/content-review', label: '内容审核', icon: ChatDotRound, badge: badges.content },
    { path: '/demand-review', label: '需求审核', icon: Tickets, badge: badges.demand, perm: 'mate:demand:query' },
    { path: '/reports', label: '举报工单', icon: Warning, badge: badges.report, perm: 'mate:risk:query' }
  ].filter(canSee)
)

const manageNav = computed(() =>
  [
    { path: '/users', label: '用户处置', icon: UserFilled, perm: 'mate:user:query' },
    { path: '/goods', label: '二手管理', icon: Goods, perm: 'mate:goods:query' },
    { path: '/settings', label: '运营配置', icon: Setting, perm: 'infra:config:query' }
  ].filter(canSee)
)

/**
 * 侧边栏只显示当前账号真能进的模块。
 * 权限列表为空（老会话/接口没返回）时不拦，保持原样。
 */
function canSee(item) {
  if (!item.perm) return true
  const list = perms.value
  if (!list.length) return true
  return list.includes('*:*:*') || list.includes(item.perm)
}

async function syncPermissions() {
  try {
    const info = await getPermissionInfo()
    const list = info?.permissions || []
    if (list.length) {
      setPermissions(list)
      perms.value = list
    }
  } catch (e) {
    // 拿不到就沿用登录时存的那份
  }
}

const initial = computed(() => (profile.nickname || '管').slice(0, 1))

async function onCommand(command) {
  if (command === 'profile') {
    router.push('/profile')
    return
  }
  if (command === 'refresh') {
    window.location.reload()
    return
  }
  if (command === 'logout') {
    await ElMessageBox.confirm('确定退出管理后台吗？', '退出登录', { type: 'warning' })
    clearAuth()
    router.replace('/login')
  }
}
</script>
