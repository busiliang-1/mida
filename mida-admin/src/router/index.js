import { createRouter, createWebHistory } from 'vue-router'
import { getToken } from '@/utils/auth'
import { goUserLogin } from '@/utils/entry'
import AdminLayout from '@/layout/AdminLayout.vue'

const routes = [
  {
    // 用户端登录成功后的落地页：收下 token 再跳工作台，避免 token 一直留在地址栏
    path: '/auth-callback',
    name: 'authCallback',
    component: () => import('@/views/AuthCallback.vue'),
    meta: { public: true, title: '登录中' }
  },
  {
    path: '/',
    component: AdminLayout,
    redirect: '/dashboard',
    children: [
      {
        path: 'dashboard',
        name: 'dashboard',
        component: () => import('@/views/Dashboard.vue'),
        meta: { title: '工作台' }
      },
      {
        path: 'auth-review',
        name: 'authReview',
        component: () => import('@/views/AuthReview.vue'),
        meta: { title: '认证审核' }
      },
      {
        path: 'content-review',
        name: 'contentReview',
        component: () => import('@/views/ContentReview.vue'),
        meta: { title: '内容审核' }
      },
      {
        path: 'goods',
        name: 'goods',
        component: () => import('@/views/Goods.vue'),
        meta: { title: '二手管理' }
      },
      {
        path: 'demand-review',
        name: 'demandReview',
        component: () => import('@/views/DemandReview.vue'),
        meta: { title: '需求审核' }
      },
      {
        path: 'reports',
        name: 'reports',
        component: () => import('@/views/Reports.vue'),
        meta: { title: '举报工单' }
      },
      {
        path: 'users',
        name: 'users',
        component: () => import('@/views/Users.vue'),
        meta: { title: '用户处置' }
      },
      {
        path: 'settings',
        name: 'settings',
        component: () => import('@/views/Settings.vue'),
        meta: { title: '运营配置' }
      },
      {
        path: 'profile',
        name: 'profile',
        component: () => import('@/views/Profile.vue'),
        meta: { title: '个人设置' }
      }
    ]
  },
  { path: '/:pathMatch(.*)*', redirect: '/dashboard' }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

router.beforeEach((to) => {
  document.title = `${to.meta?.title || '管理后台'} · 觅搭`
  if (to.meta?.public) return true
  if (!getToken()) {
    goUserLogin(to.fullPath)
    return false
  }
  return true
})

export default router
