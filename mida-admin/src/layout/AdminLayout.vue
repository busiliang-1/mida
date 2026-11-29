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
          <el-tag effect="plain" round type="success">后端 48080</el-tag>
          <el-dropdown trigger="click" @command="onCommand">
            <button class="profile-btn">
              <span class="profile-avatar">{{ initial }}</span>
              <span class="profile-name">{{ profile.nickname || '管理员' }}</span>
              <el-icon><ArrowDown /></el-icon>
            </button>
            <template #dropdown>
              <el-dropdown-menu>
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
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import { DataBoard, UserFilled, ChatDotRound, Warning, Setting, ArrowDown, Tickets } from '@element-plus/icons-vue'
import { clearAuth, getProfile } from '@/utils/auth'

const route = useRoute()
const router = useRouter()
const profile = getProfile() || {}

const auditNav = [
  { path: '/dashboard', label: '工作台', icon: DataBoard },
  { path: '/auth-review', label: '认证审核', icon: UserFilled },
  { path: '/content-review', label: '内容审核', icon: ChatDotRound },
  { path: '/demand-review', label: '需求审核', icon: Tickets },
  { path: '/reports', label: '举报工单', icon: Warning }
]

const manageNav = [
  { path: '/users', label: '用户处置', icon: UserFilled },
  { path: '/settings', label: '运营配置', icon: Setting }
]

const initial = computed(() => (profile.nickname || '管').slice(0, 1))

async function onCommand(command) {
  if (command === 'refresh') {
    window.location.reload()
    return
  }
  if (command === 'logout') {
    await ElMessageBox.confirm('确定退出管理后台吗？', '退出登录', { type: 'warning' })
    clearAuth()
    router.replace({ name: 'login' })
  }
}
</script>
