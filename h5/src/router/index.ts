import { createRouter, createWebHashHistory, type RouteRecordRaw } from 'vue-router'
import { getToken } from '@/api/request'
import { useUserStore } from '@/stores/user'

// 前端乙负责的路由（A2 内容页）。核心页路由（登录/广场/聊天/钱包）由前端甲接入。
// 使用 hash 模式，便于 Capacitor 壳内直接加载打包产物。
const routes: RouteRecordRaw[] = [
  { path: '/', redirect: '/feed' },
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
  {
    // 壳能力自检 + 运行时接口地址（真机联调用，不进底栏）
    path: '/bridge-check',
    name: 'bridge-check',
    component: () => import('@/views/debug/BridgeCheck.vue'),
    meta: { title: '壳能力自检' },
  },
]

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
