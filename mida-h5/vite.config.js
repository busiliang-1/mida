import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { fileURLToPath, URL } from 'node:url'

const target = process.env.VITE_PROXY_TARGET || 'http://127.0.0.1:48080'

export default defineConfig({
  plugins: [vue()],
  define: {
    global: 'globalThis'
  },
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url))
    }
  },
  server: {
    host: '0.0.0.0',
    port: 5173,
    proxy: {
      '/api': { target, changeOrigin: true },
      '/app-api': { target, changeOrigin: true },
      '/admin-api': { target, changeOrigin: true },
      '/ws': { target, changeOrigin: true, ws: true }
    }
  },
  test: {
    environment: 'jsdom',
    include: ['tests/**/*.spec.js']
  }
})
