<template>
  <div class="app-shell">
    <AppSidebar />
    <div class="app-shell__main">
      <router-view />
    </div>
  </div>
</template>

<script setup>
import AppSidebar from '@/components/AppSidebar.vue'
</script>

<style scoped>
.app-shell {
  min-height: 100vh;
  max-width: var(--mida-shell-width);
  margin: 0 auto;
  background: var(--mida-bg);
  position: relative;
}

.app-shell__main {
  min-height: 100vh;
}

/* 桌面端：左侧固定导航，正文让出导航宽度；移动端保持原有单列布局 */
@media (min-width: 1024px) {
  .app-shell {
    padding-left: 232px;
  }
}

@media (min-width: 760px) and (max-width: 1023px) {
  .app-shell {
    box-shadow: 0 0 0 1px rgba(31, 35, 41, 0.05), 0 24px 70px rgba(31, 35, 41, 0.13);
  }
}
</style>
