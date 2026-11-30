import { defineConfig } from 'vitest/config'
import vue from '@vitejs/plugin-vue'
import { fileURLToPath, URL } from 'node:url'

// https://vitejs.dev/config/
export default defineConfig({
  plugins: [vue()],
  test: {
    environment: 'node',
    globals: true,
    include: ['src/**/*.spec.ts'],
  },
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
  server: {
    host: true,
    port: 5173,
    // 本地联调：/api 代理到后端（默认 48080），走 http://<电脑局域网IP>:48080
    proxy: {
      '/api': {
        target: 'http://localhost:48080',
        changeOrigin: true,
      },
    },
  },
  build: {
    // H5 打包产物供 Capacitor 壳加载
    outDir: 'dist',
    target: 'es2018',
  },
})
