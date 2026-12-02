<template>
  <!-- 与前端甲 main 分支 mida-h5/src/components/TabBar.vue 保持同一套 5 tab 口径；
       route 模式由当前路径自动高亮，不再由前端乙自己维护 active 状态。 -->
  <van-tabbar
    route
    fixed
    placeholder
    safe-area-inset-bottom
    active-color="#ff7a45"
    inactive-color="#86909c"
  >
    <van-tabbar-item replace to="/plaza" icon="wap-home-o">广场</van-tabbar-item>
    <van-tabbar-item replace to="/social" icon="friends-o">交友</van-tabbar-item>
    <van-tabbar-item replace to="/market" icon="shop-o">二手</van-tabbar-item>
    <van-tabbar-item replace to="/sessions" icon="chat-o">消息</van-tabbar-item>
    <van-tabbar-item replace to="/profile" icon="user-o">我的</van-tabbar-item>
  </van-tabbar>
</template>
