import { createRouter, createWebHashHistory, type RouteRecordRaw } from 'vue-router'
import { getToken } from '@/api/request'
import { useUserStore } from '@/stores/user'

// 前端乙负责的路由（A2 内容页）。一级 tab 已按前端甲 main 分支统一为
// 广场/交友/二手/消息/我的；旧路径（/feed /goods /member /user/:id）保留兼容。
// 使用 hash 模式，便于 Capacitor 壳内直接加载打包产物。
const routes: RouteRecordRaw[] = [
  { path: '/', redirect: '/plaza' },
  {
    path: '/plaza',
    name: 'plaza',
    component: () => import('@/views/plaza/PlazaView.vue'),
    meta: { title: '广场', tab: true },
  },
  {
    path: '/social',
    name: 'social',
    component: () => import('@/views/placeholder/ModulePlaceholder.vue'),
    meta: { title: '交友', tab: true, description: '交友中心（附近的人 / 心动滑卡 / 我的搭子）由前端甲提供，集成后开放。' },
  },
  {
    path: '/market',
    name: 'market',
    component: () => import('@/views/goods/GoodsListView.vue'),
    meta: { title: '二手集市', tab: true },
  },
  {
    path: '/sessions',
    name: 'sessions',
    component: () => import('@/views/placeholder/ModulePlaceholder.vue'),
    meta: { title: '消息', tab: true, description: '消息与会话页面由前端甲提供，集成后开放。' },
  },
  {
    path: '/profile',
    name: 'profile',
    component: () => import('@/views/profile/ProfileView.vue'),
    meta: { title: '我的', tab: true },
  },
  // 旧入口兼容：保留原内容页路径，便于已有跳转与收藏不失效
  {
    path: '/feed',
    name: 'feed',
    component: () => import('@/views/feed/FeedView.vue'),
    meta: { title: '搭子动态', tab: true },
  },
  {
    path: '/publish',
    name: 'publish',
    component: () => import('@/views/publish/PublishView.vue'),
    meta: { title: '发动态' },
  },
  {
    path: '/post/:id',
    name: 'post-detail',
    component: () => import('@/views/feed/PostDetail.vue'),
    meta: { title: '动态详情' },
  },
  {
    path: '/user/me',
    name: 'homepage-me',
    component: () => import('@/views/profile/HomeView.vue'),
    meta: { title: '我的主页', tab: true },
  },
  {
    path: '/user/:id',
    name: 'homepage',
    component: () => import('@/views/profile/HomeView.vue'),
    meta: { title: '个人主页' },
  },
  {
    path: '/goods',
    name: 'goods',
    component: () => import('@/views/goods/GoodsListView.vue'),
    meta: { title: '二手市场', tab: true },
  },
  {
    path: '/goods/publish',
    name: 'goods-publish',
    component: () => import('@/views/goods/GoodsPublish.vue'),
    meta: { title: '挂售闲置' },
  },
  {
    path: '/goods/:id',
    name: 'goods-detail',
    component: () => import('@/views/goods/GoodsDetail.vue'),
    meta: { title: '商品详情' },
  },
  {
    path: '/goods/orders',
    name: 'goods-orders',
    component: () => import('@/views/goods/GoodsOrders.vue'),
    meta: { title: '我的二手订单' },
  },
  {
    path: '/member',
    name: 'member',
    component: () => import('@/views/member/MemberView.vue'),
    meta: { title: '会员中心', tab: true },
  },
]

// 壳能力自检页仅 dev/test 注册，不进生产包（真机联调用）
if (import.meta.env.DEV || import.meta.env.MODE === 'test') {
  routes.push({
    path: '/bridge-check',
    name: 'bridge-check',
    component: () => import('@/views/debug/BridgeCheck.vue'),
    meta: { title: '壳能力自检' },
  })
}

const router = createRouter({
  history: createWebHashHistory(),
  routes,
})

// 预热门禁：有登录态就把用户资料（含 authLevel）拉一次，保证各页面的
// L2/L3 判断拿到真实等级（不 await，避免阻塞首屏；需要的页面自己 await ensureProfile）。
router.beforeEach(() => {
  if (getToken()) {
    void useUserStore().ensureProfile()
  }
})

router.afterEach((to) => {
  document.title = to.meta.title ? `${String(to.meta.title)} · 觅搭` : '觅搭'
})

export default router
