<template>
  <div class="app-shell">
    <router-view />
  </div>
</template>

<style scoped>
.app-shell {
  min-height: 100vh;
  max-width: var(--mida-shell-width);
  margin: 0 auto;
  background: var(--mida-bg);
  position: relative;
}

@media (min-width: 760px) {
  .app-shell {
    box-shadow: 0 0 0 1px rgba(31, 35, 41, 0.05), 0 24px 70px rgba(31, 35, 41, 0.13);
  }
}
</style>
