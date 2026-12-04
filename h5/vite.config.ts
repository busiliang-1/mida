import { defineConfig } from 'vitest/config'
import { loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'
import { fileURLToPath, URL } from 'node:url'

// https://vitejs.dev/config/
export default defineConfig(({ mode }) => {
  // Hybrid 模式：联调后端（默认 48080）；可用 VITE_PROXY_TARGET 覆盖，例如后端不在本机时。
  // Mock 模式下这些代理不会被请求命中，保持现状即可。
  const env = loadEnv(mode, '.', '')
  const proxyTarget = env.VITE_PROXY_TARGET || 'http://127.0.0.1:48080'

  return {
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
      proxy: {
        '/api': { target: proxyTarget, changeOrigin: true },
        '/app-api': { target: proxyTarget, changeOrigin: true },
        '/admin-api': { target: proxyTarget, changeOrigin: true },
        '/ws': { target: proxyTarget, changeOrigin: true, ws: true },
      },
    },
    build: {
      // H5 打包产物供 Capacitor 壳加载
      outDir: 'dist',
      target: 'es2018',
    },
  }
})
