import type { CapacitorConfig } from '@capacitor/cli'

// A3 安卓壳配置：npx cap add android 后把 H5 产物（dist）包进原生壳。
// API_BASE 在 .env.production 里配置为 http://<电脑局域网IP>:48080/api/v1（换网络改 IP 重新打包）。
const config: CapacitorConfig = {
  appId: 'com.mida.app',
  appName: '觅搭',
  webDir: 'dist',
  android: {
    allowMixedContent: true, // 局域网 HTTP 后端
  },
}

export default config
