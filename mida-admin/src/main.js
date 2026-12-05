import { createApp } from 'vue'
import ElementPlus from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import * as ElementPlusIconsVue from '@element-plus/icons-vue'
import 'element-plus/dist/index.css'
import '@/styles/index.css'
import App from './App.vue'
import router from './router'
import { clearAuth } from '@/utils/auth'

const app = createApp(App)

for (const [key, component] of Object.entries(ElementPlusIconsVue)) {
  app.component(key, component)
}

app.use(ElementPlus, { locale: zhCn })
app.use(router)

window.addEventListener('mida-admin-unauthorized', () => {
  clearAuth()
  const current = router.currentRoute.value
  router.replace({ path: '/login', query: current.path === '/login' ? {} : { redirect: current.fullPath } })
})

app.mount('#app')
